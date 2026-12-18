package com.example.detection

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.data.model.DetectedCandidateBox
import com.example.data.model.DetectionFrameResult
import com.example.data.model.HazardSeverity
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class PotholeFrameAnalyzer(
    private val getSensitivityLevel: () -> Int,
    private val onResult: (DetectionFrameResult) -> Unit
) : ImageAnalysis.Analyzer {

    private var lastAnalyzedMs = 0L

    override fun analyze(image: ImageProxy) {
        try {
            val now = System.currentTimeMillis()
            if (now - lastAnalyzedMs < 140L) {
                return
            }
            lastAnalyzedMs = now

            val yPlane = image.planes.firstOrNull() ?: return
            val buffer = yPlane.buffer
            val rowStride = yPlane.rowStride
            val pixelStride = yPlane.pixelStride
            val width = image.width
            val height = image.height
            if (width < 64 || height < 64) return

            // Analyze lower road Region of Interest (ROI)
            val cols = 10
            val rows = 6
            val roiLeft = (width * 0.12f).toInt()
            val roiRight = (width * 0.88f).toInt()
            val roiTop = (height * 0.42f).toInt()
            val roiBottom = (height * 0.92f).toInt()

            val cellW = max(4, (roiRight - roiLeft) / cols)
            val cellH = max(4, (roiBottom - roiTop) / rows)

            val cellMeans = FloatArray(cols * rows)
            val cellGradients = FloatArray(cols * rows)
            var totalEdgeEnergy = 0f

            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val startX = roiLeft + c * cellW
                    val startY = roiTop + r * cellH
                    var sum = 0L
                    var gradSum = 0L
                    var count = 0

                    val step = 3
                    var y = startY
                    while (y < startY + cellH - step && y < height - step) {
                        var x = startX
                        while (x < startX + cellW - step && x < width - step) {
                            val idx = y * rowStride + x * pixelStride
                            val idxRight = y * rowStride + (x + step) * pixelStride
                            val idxDown = (y + step) * rowStride + x * pixelStride
                            if (idx >= 0 && idxRight < buffer.limit() && idxDown < buffer.limit()) {
                                val lum = buffer.get(idx).toInt() and 0xFF
                                val lumR = buffer.get(idxRight).toInt() and 0xFF
                                val lumD = buffer.get(idxDown).toInt() and 0xFF
                                sum += lum
                                gradSum += abs(lum - lumR) + abs(lum - lumD)
                                count++
                            }
                            x += step
                        }
                        y += step
                    }

                    val cellIdx = r * cols + c
                    val mean = if (count > 0) sum.toFloat() / count else 128f
                    val grad = if (count > 0) gradSum.toFloat() / count else 0f
                    cellMeans[cellIdx] = mean
                    cellGradients[cellIdx] = grad
                    totalEdgeEnergy += grad
                }
            }

            val sortedMeans = cellMeans.sortedArray()
            val roadBaseline = sortedMeans[sortedMeans.size / 2].coerceAtLeast(32f)
            val meanGradient = totalEdgeEnergy / (cols * rows)

            val sensitivity = getSensitivityLevel().coerceIn(1, 3)
            val dropThreshold = when (sensitivity) {
                1 -> 38f
                2 -> 28f
                else -> 20f
            }
            val gradThreshold = when (sensitivity) {
                1 -> 26f
                2 -> 19f
                else -> 14f
            }

            val boxes = mutableListOf<DetectedCandidateBox>()
            var anomalousCells = 0

            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val idx = r * cols + c
                    val darknessDrop = roadBaseline - cellMeans[idx]
                    val localGrad = cellGradients[idx]

                    // Pothole signature: dark cavity drop compared to road surface + rough rim edge contrast
                    if (darknessDrop >= dropThreshold && localGrad >= gradThreshold) {
                        anomalousCells++
                        val rawConf = ((darknessDrop / 60f) * 55f + (localGrad / 45f) * 45f)
                            .toInt()
                            .coerceIn(52, 98)

                        val severity = when {
                            rawConf >= 86 || darknessDrop > 52f -> HazardSeverity.CRITICAL
                            rawConf >= 74 -> HazardSeverity.SEVERE
                            else -> HazardSeverity.MODERATE
                        }

                        val leftF = 0.12f + c * (0.76f / cols)
                        val topF = 0.42f + r * (0.50f / rows)
                        val rightF = min(0.95f, leftF + (0.76f / cols))
                        val bottomF = min(0.96f, topF + (0.50f / rows))

                        if (boxes.size < 3) {
                            boxes.add(
                                DetectedCandidateBox(
                                    leftFraction = leftF,
                                    topFraction = topF,
                                    rightFraction = rightF,
                                    bottomFraction = bottomF,
                                    confidencePercent = rawConf,
                                    severity = severity
                                )
                            )
                        }
                    }
                }
            }

            val topConfidence = boxes.maxOfOrNull { it.confidencePercent } ?: 0
            val roughness = (meanGradient * 2.1f + anomalousCells * 8f).toInt().coerceIn(0, 100)
            val detected = boxes.isNotEmpty() && topConfidence >= (72 - sensitivity * 6)

            onResult(
                DetectionFrameResult(
                    potholeDetected = detected,
                    confidencePercent = topConfidence,
                    roadRoughnessIndex = roughness,
                    darkAnomalyRatio = anomalousCells.toFloat() / (cols * rows),
                    edgeContrastScore = meanGradient,
                    boxes = boxes,
                    analyzedAtMs = now
                )
            )
        } finally {
            image.close()
        }
    }
}
