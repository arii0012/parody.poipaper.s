package com.codewall

import kotlin.math.max
import kotlin.math.min

/** Defensive Wavefront OBJ geometry reader. Materials and external texture files are intentionally ignored. */
object ObjImporter {
    private const val MAX_VERTICES = 200_000
    private const val MAX_TRIANGLES = 400_000
    private const val MAX_FACE_VERTICES = 64

    fun parse(source:String):Mesh? {
        val vertices=ArrayList<Float>(8192)
        val triangles=ArrayList<Int>(16384)
        try {
            source.lineSequence().forEach { raw ->
                val line=raw.substringBefore('#').trim()
                if(line.isEmpty()) return@forEach
                val parts=line.split(Regex("\\s+"))
                when(parts[0]) {
                    "v" -> {
                        if(parts.size<4 || vertices.size/3>=MAX_VERTICES) return null
                        val x=parts[1].toFloatOrNull() ?: return null
                        val y=parts[2].toFloatOrNull() ?: return null
                        val z=parts[3].toFloatOrNull() ?: return null
                        if(!x.isFinite() || !y.isFinite() || !z.isFinite()) return null
                        vertices.add(x);vertices.add(y);vertices.add(z)
                    }
                    "f" -> {
                        if(parts.size<4 || parts.size>MAX_FACE_VERTICES+1) return null
                        val count=vertices.size/3
                        if(count<3) return null
                        val face=IntArray(parts.size-1)
                        for(i in 1 until parts.size) {
                            val token=parts[i].substringBefore('/')
                            val rawIndex=token.toIntOrNull() ?: return null
                            val index=if(rawIndex>0)rawIndex-1 else count+rawIndex
                            if(index<0 || index>=count) return null
                            face[i-1]=index
                        }
                        for(i in 1 until face.size-1) {
                            triangles.add(face[0]);triangles.add(face[i]);triangles.add(face[i+1])
                            if(triangles.size/3>MAX_TRIANGLES) return null
                        }
                    }
                }
            }
        } catch (_:Exception) { return null }
        if(vertices.size<9 || triangles.size<3) return null
        var minX=Float.POSITIVE_INFINITY;var minY=Float.POSITIVE_INFINITY;var minZ=Float.POSITIVE_INFINITY
        var maxX=Float.NEGATIVE_INFINITY;var maxY=Float.NEGATIVE_INFINITY;var maxZ=Float.NEGATIVE_INFINITY
        for(i in vertices.indices step 3) {
            minX=min(minX,vertices[i]);maxX=max(maxX,vertices[i])
            minY=min(minY,vertices[i+1]);maxY=max(maxY,vertices[i+1])
            minZ=min(minZ,vertices[i+2]);maxZ=max(maxZ,vertices[i+2])
        }
        val cx=(minX+maxX)*.5f;val cy=(minY+maxY)*.5f;val cz=(minZ+maxZ)*.5f
        val extent=max(maxX-minX,max(maxY-minY,maxZ-minZ))
        if(!extent.isFinite() || extent<1e-6f) return null
        val scale=1.8f/extent
        val normalized=FloatArray(vertices.size)
        for(i in vertices.indices step 3) {
            normalized[i]=(vertices[i]-cx)*scale
            normalized[i+1]=(vertices[i+1]-cy)*scale
            normalized[i+2]=(vertices[i+2]-cz)*scale
        }
        return Mesh(normalized,triangles.toIntArray())
    }
}
