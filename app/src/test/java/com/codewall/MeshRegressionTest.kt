package com.codewall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MeshRegressionTest {
    @Test
    fun cleanedCentersAndNormalizesGeometry() {
        val mesh = Mesh(
            floatArrayOf(0f, 0f, 0f, 2f, 0f, 0f, 0f, 2f, 0f),
            intArrayOf(0, 1, 2)
        ).cleaned()

        assertEquals(1, mesh.triCount)
        val centerX = (mesh.v[0] + mesh.v[3] + mesh.v[6]) / 3f
        val centerY = (mesh.v[1] + mesh.v[4] + mesh.v[7]) / 3f
        assertEquals(0f, centerX, 0.0001f)
        assertEquals(0f, centerY, 0.0001f)
        var radius = 0f
        for (i in 0 until mesh.vertCount) {
            val x = mesh.v[i * 3]
            val y = mesh.v[i * 3 + 1]
            val z = mesh.v[i * 3 + 2]
            radius = kotlin.math.max(radius, kotlin.math.sqrt(x * x + y * y + z * z))
        }
        assertEquals(1f, radius, 0.0001f)
    }

    @Test
    fun cleanedDropsDegenerateAndOutOfRangeTriangles() {
        val mesh = Mesh(
            floatArrayOf(
                0f, 0f, 0f,
                1f, 0f, 0f,
                0f, 1f, 0f,
                0f, 0f, 1f
            ),
            intArrayOf(0, 1, 2, 0, 0, 3, 0, 1, 99)
        ).cleaned()

        assertEquals(1, mesh.triCount)
        assertTrue(mesh.t.all { it in 0 until mesh.vertCount })
    }

    @Test
    fun axisCorrectionRotatesZUpToYUp() {
        val mesh = Mesh(
            floatArrayOf(0f, 0f, 0f, 1f, 2f, 3f, 0f, 1f, 0f),
            intArrayOf(0, 1, 2)
        ).axisFixed(1)

        assertEquals(1f, mesh.v[3], 0f)
        assertEquals(3f, mesh.v[4], 0f)
        assertEquals(-2f, mesh.v[5], 0f)
    }

    @Test
    fun preparedTriangleContainsNormalsAndThreeEdges() {
        val prepared = Mesh(
            floatArrayOf(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f),
            intArrayOf(0, 1, 2)
        ).cleaned().prepare()

        assertEquals(3, prepared.tn.size)
        assertEquals(3, prepared.edges.size / 2)
        assertTrue(prepared.tn[2] > 0.99f)
    }

    @Test
    fun closedTetrahedronIsRecognizedAsWatertight() {
        val mesh = Mesh(
            floatArrayOf(
                1f, 1f, 1f,
                -1f, -1f, 1f,
                -1f, 1f, -1f,
                1f, -1f, -1f
            ),
            intArrayOf(
                0, 2, 1,
                0, 1, 3,
                0, 3, 2,
                1, 2, 3
            )
        ).cleaned()

        assertTrue(mesh.isClosed())
    }
}
