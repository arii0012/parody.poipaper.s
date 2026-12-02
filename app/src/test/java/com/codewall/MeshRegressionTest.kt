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
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY
        var radius = 0f
        for (i in 0 until mesh.vertCount) {
            val x = mesh.v[i * 3]
            val y = mesh.v[i * 3 + 1]
            val z = mesh.v[i * 3 + 2]
            minX = kotlin.math.min(minX, x); maxX = kotlin.math.max(maxX, x)
            minY = kotlin.math.min(minY, y); maxY = kotlin.math.max(maxY, y)
            minZ = kotlin.math.min(minZ, z); maxZ = kotlin.math.max(maxZ, z)
            radius = kotlin.math.max(radius, kotlin.math.sqrt(x * x + y * y + z * z))
        }
        assertEquals(0f, minX + maxX, 0.0001f)
        assertEquals(0f, minY + maxY, 0.0001f)
        assertEquals(0f, minZ + maxZ, 0.0001f)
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

    @Test
    fun objParserTriangulatesPolygonsAndSupportsNegativeIndices() {
        val source = """
            v 0 0 0
            v 1 0 0
            v 1 1 0
            v 0 1 0
            f -4 -3 -2 -1
        """.trimIndent()
        val mesh = ObjParser.parse(source.toByteArray(Charsets.UTF_8))

        assertEquals(2, mesh.triCount)
        assertTrue(mesh.t.all { it in 0 until mesh.vertCount })
    }

    @Test(expected = ModelException::class)
    fun objParserRejectsOutOfRangeFaceIndices() {
        val source = "v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 4"
        ObjParser.parse(source.toByteArray(Charsets.UTF_8))
    }

    @Test(expected = ModelException::class)
    fun objParserRejectsNonFiniteVertexCoordinates() {
        val source = "v NaN 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3"
        ObjParser.parse(source.toByteArray(Charsets.UTF_8))
    }
}
