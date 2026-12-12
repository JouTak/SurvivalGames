package ru.joutak.sg.world

class SurfaceMap(
    val minX: Int,
    val minZ: Int,
    val width: Int,
    val depth: Int,
    heights: ShortArray
) {
    private val heights = heights.copyOf()

    init {
        require(width > 0 && depth > 0)
        require(width.toLong() * depth == heights.size.toLong())
    }

    operator fun get(x: Int, z: Int): Int? {
        val lx = x.toLong() - minX
        val lz = z.toLong() - minZ

        if (lx !in 0L until width.toLong()) return null
        if (lz !in 0L until depth.toLong()) return null

        return heights[lz.toInt() * width + lx.toInt()].toInt()
    }

    fun isOutsideSurface(
        x: Int,
        y: Double,
        z: Int,
        below: Double = 3.0,
        above: Double = 5.0
    ): Boolean {
        require(below >= 0.0 && above >= 0.0)
        val height = this[x, z] ?: return false
        return y - height !in -below..above
    }

    internal fun copyHeights(): ShortArray = heights.copyOf()
}
