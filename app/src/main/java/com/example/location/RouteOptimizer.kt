package com.example.location

import com.example.data.model.HazardSeverity
import com.example.data.model.HazardStatus
import com.example.data.model.HazardType
import com.example.data.model.RoadHazard
import com.example.data.model.RoutePlan
import com.example.data.model.RoutePoint
import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

object RouteOptimizer {

    /**
     * Computes both a direct route and a hazard-avoidance detour over a 2D weighted spatial grid.
     * Each grid node incurs a penalty proportional to nearby active potholes, workzones, and subsidence.
     */
    fun computeSafeRoute(
        origin: RoutePoint,
        destination: RoutePoint,
        originLabel: String,
        destinationLabel: String,
        hazards: List<RoadHazard>
    ): RoutePlan {
        val activeHazards = hazards.filter { it.hazardStatus == HazardStatus.ACTIVE }
        val directPath = buildDirectPath(origin, destination, steps = 16)
        val directDist = max(120, GeoUtils.distanceMeters(origin.latitude, origin.longitude, destination.latitude, destination.longitude))

        // Build bounding corridor around origin <-> destination with safety margin
        val latSpan = abs(destination.latitude - origin.latitude).coerceAtLeast(0.008)
        val lngSpan = abs(destination.longitude - origin.longitude).coerceAtLeast(0.008)
        val minLat = min(origin.latitude, destination.latitude) - latSpan * 0.45
        val maxLat = max(origin.latitude, destination.latitude) + latSpan * 0.45
        val minLng = min(origin.longitude, destination.longitude) - lngSpan * 0.45
        val maxLng = max(origin.longitude, destination.longitude) + lngSpan * 0.45

        val gridCols = 17
        val gridRows = 17

        fun nodePoint(r: Int, c: Int): RoutePoint {
            val lat = minLat + (r.toDouble() / (gridRows - 1)) * (maxLat - minLat)
            val lng = minLng + (c.toDouble() / (gridCols - 1)) * (maxLng - minLng)
            return RoutePoint(lat, lng)
        }

        fun nearestNode(pt: RoutePoint): Pair<Int, Int> {
            val r = (((pt.latitude - minLat) / (maxLat - minLat)) * (gridRows - 1))
                .roundToInt().coerceIn(0, gridRows - 1)
            val c = (((pt.longitude - minLng) / (maxLng - minLng)) * (gridCols - 1))
                .roundToInt().coerceIn(0, gridCols - 1)
            return r to c
        }

        val hazardAvoidRadiusM = max(180.0, directDist * 0.14).coerceAtMost(650.0)

        fun pointHazardRisk(pt: RoutePoint): Double {
            var risk = 0.0
            for (h in activeHazards) {
                val d = GeoUtils.distanceMeters(pt.latitude, pt.longitude, h.latitude, h.longitude).toDouble()
                if (d < hazardAvoidRadiusM) {
                    val proximity = 1.0 - (d / hazardAvoidRadiusM)
                    val typeMult = if (h.hazardType == HazardType.WORKZONE) 1.4 else 1.0
                    val sevWeight = when (h.hazardSeverity) {
                        HazardSeverity.CRITICAL -> 18.0
                        HazardSeverity.SEVERE -> 9.0
                        HazardSeverity.MODERATE -> 4.0
                        HazardSeverity.LOW -> 1.5
                    }
                    risk += proximity * proximity * sevWeight * typeMult
                }
            }
            return risk
        }

        val directRisk = directPath.sumOf { pointHazardRisk(it) }.roundToInt()

        val startNode = nearestNode(origin)
        val endNode = nearestNode(destination)

        val totalNodes = gridRows * gridCols
        val distCost = DoubleArray(totalNodes) { Double.POSITIVE_INFINITY }
        val prevNode = IntArray(totalNodes) { -1 }

        data class NodeState(val idx: Int, val cost: Double) : Comparable<NodeState> {
            override fun compareTo(other: NodeState): Int = cost.compareTo(other.cost)
        }

        val startIdx = startNode.first * gridCols + startNode.second
        val endIdx = endNode.first * gridCols + endNode.second
        distCost[startIdx] = 0.0

        val pq = PriorityQueue<NodeState>()
        pq.add(NodeState(startIdx, 0.0))

        val dirs = arrayOf(
            -1 to 0, 1 to 0, 0 to -1, 0 to 1,
            -1 to -1, -1 to 1, 1 to -1, 1 to 1
        )

        while (pq.isNotEmpty()) {
            val cur = pq.poll() ?: break
            if (cur.cost > distCost[cur.idx]) continue
            if (cur.idx == endIdx) break

            val r = cur.idx / gridCols
            val c = cur.idx % gridCols
            val curPt = nodePoint(r, c)

            for ((dr, dc) in dirs) {
                val nr = r + dr
                val nc = c + dc
                if (nr !in 0 until gridRows || nc !in 0 until gridCols) continue
                val nextIdx = nr * gridCols + nc
                val nextPt = nodePoint(nr, nc)

                val stepDist = GeoUtils.distanceMeters(
                    curPt.latitude, curPt.longitude, nextPt.latitude, nextPt.longitude
                ).toDouble().coerceAtLeast(10.0)

                val penalty = pointHazardRisk(nextPt) * (directDist * 0.28)
                val nextCost = cur.cost + stepDist + penalty

                if (nextCost < distCost[nextIdx]) {
                    distCost[nextIdx] = nextCost
                    prevNode[nextIdx] = cur.idx
                    pq.add(NodeState(nextIdx, nextCost))
                }
            }
        }

        // Reconstruct path
        val rawSafe = mutableListOf<RoutePoint>()
        var trace = endIdx
        while (trace != -1) {
            rawSafe.add(nodePoint(trace / gridCols, trace % gridCols))
            trace = prevNode[trace]
        }
        rawSafe.reverse()

        val safePath = if (rawSafe.size >= 2) {
            listOf(origin) + rawSafe.drop(1).dropLast(1) + listOf(destination)
        } else {
            directPath
        }

        val reroutedDist = max(
            directDist,
            safePath.zipWithNext().sumOf { (a, b) ->
                GeoUtils.distanceMeters(a.latitude, a.longitude, b.latitude, b.longitude)
            }
        )
        val safeRisk = safePath.sumOf { pointHazardRisk(it) }.roundToInt()

        // Count hazards strictly near direct path that are avoided by safe path
        val directExposedIds = activeHazards.filter { h ->
            directPath.any { pt ->
                GeoUtils.distanceMeters(pt.latitude, pt.longitude, h.latitude, h.longitude) <= hazardAvoidRadiusM * 0.75
            }
        }.map { it.id }.toSet()

        val safeExposedIds = activeHazards.filter { h ->
            safePath.any { pt ->
                GeoUtils.distanceMeters(pt.latitude, pt.longitude, h.latitude, h.longitude) <= hazardAvoidRadiusM * 0.55
            }
        }.map { it.id }.toSet()

        val avoidedCount = (directExposedIds - safeExposedIds).size

        val safetyScore = (100 - min(85, safeRisk * 3)).coerceIn(15, 100)

        return RoutePlan(
            originLabel = originLabel,
            destinationLabel = destinationLabel,
            directPath = directPath,
            safePath = safePath,
            directDistanceMeters = directDist,
            reroutedDistanceMeters = reroutedDist,
            hazardsAvoided = avoidedCount,
            directRiskScore = directRisk,
            safeRiskScore = safeRisk,
            safetyScore = safetyScore
        )
    }

    private fun buildDirectPath(origin: RoutePoint, dest: RoutePoint, steps: Int): List<RoutePoint> {
        return (0..steps).map { i ->
            val t = i.toDouble() / steps
            RoutePoint(
                latitude = origin.latitude + (dest.latitude - origin.latitude) * t,
                longitude = origin.longitude + (dest.longitude - origin.longitude) * t
            )
        }
    }
}
