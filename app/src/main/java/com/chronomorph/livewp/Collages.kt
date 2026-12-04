package com.chronomorph.livewp

object Collages {
    val names = listOf(
        "2 Columns", "2 Rows", "2×2 Grid", "3 Columns", "3 Rows", "3×3 Grid", "Hero + 2", "Hero + 3 Bottom", "Top + 2", "Hero Strip",
        "L-Shape", "Staircase", "Mosaic A", "Mosaic B", "Mosaic 7", "Stacked Cards", "Picture-in-Picture", "PiP Quad", "Centered Frame", "Triptych",
        "Filmstrip", "Barcode", "Brick Wall", "Windowpane 2×3", "3×2 Grid", "4×4 Grid", "Cross", "Tiles 3×4", "Spotlight", "Pinwheel"
    )
    const val FREEFORM = 31

    private fun g(cols: Int, rows: Int): List<Cell> {
        val out = ArrayList<Cell>()
        for (r in 0 until rows) for (c in 0 until cols) out.add(Cell(c / cols.toFloat(), r / rows.toFloat(), 1f / cols, 1f / rows))
        return out
    }
    private fun r(x: Float, y: Float, w: Float, h: Float) = Cell(x, y, w, h)

    fun layout(id: Int): MutableList<Cell> {
        val l: List<Cell> = when (id) {
            1 -> g(2, 1)
            2 -> g(1, 2)
            3 -> g(2, 2)
            4 -> g(3, 1)
            5 -> g(1, 3)
            6 -> g(3, 3)
            7 -> listOf(r(0f, 0f, .66f, 1f), r(.66f, 0f, .34f, .5f), r(.66f, .5f, .34f, .5f))
            8 -> listOf(r(0f, 0f, 1f, .7f), r(0f, .7f, .333f, .3f), r(.333f, .7f, .334f, .3f), r(.667f, .7f, .333f, .3f))
            9 -> listOf(r(0f, 0f, 1f, .5f), r(0f, .5f, .5f, .5f), r(.5f, .5f, .5f, .5f))
            10 -> listOf(r(0f, 0f, 1f, .6f), r(0f, .6f, .25f, .4f), r(.25f, .6f, .25f, .4f), r(.5f, .6f, .25f, .4f), r(.75f, .6f, .25f, .4f))
            11 -> listOf(r(0f, 0f, .6f, 1f), r(.6f, 0f, .4f, .333f), r(.6f, .333f, .4f, .334f), r(.6f, .667f, .4f, .333f))
            12 -> listOf(r(0f, 0f, .25f, 1f), r(.25f, .25f, .25f, .75f), r(.5f, .5f, .25f, .5f), r(.75f, .75f, .25f, .25f))
            13 -> listOf(r(0f, 0f, .6f, .4f), r(.6f, 0f, .4f, .25f), r(.6f, .25f, .4f, .35f), r(0f, .4f, .3f, .6f), r(.3f, .4f, .3f, .6f), r(.6f, .6f, .4f, .4f))
            14 -> listOf(r(0f, 0f, .5f, .3f), r(.5f, 0f, .5f, .45f), r(0f, .3f, .5f, .35f), r(.5f, .45f, .5f, .3f), r(0f, .65f, .5f, .35f), r(.5f, .75f, .5f, .25f))
            15 -> listOf(r(0f, 0f, .4f, .5f), r(.4f, 0f, .6f, .25f), r(.4f, .25f, .3f, .25f), r(.7f, .25f, .3f, .25f), r(0f, .5f, .3f, .5f), r(.3f, .5f, .7f, .25f), r(.3f, .75f, .7f, .25f))
            16 -> listOf(r(.05f, .04f, .7f, .4f), r(.2f, .3f, .7f, .4f), r(.1f, .56f, .75f, .4f))
            17 -> listOf(r(0f, 0f, 1f, 1f), r(.55f, .66f, .4f, .28f))
            18 -> listOf(r(0f, 0f, 1f, 1f), r(.04f, .03f, .3f, .2f), r(.66f, .03f, .3f, .2f), r(.04f, .77f, .3f, .2f), r(.66f, .77f, .3f, .2f))
            19 -> listOf(r(0f, 0f, 1f, 1f), r(.2f, .2f, .6f, .6f))
            20 -> listOf(r(0f, .1f, .333f, .8f), r(.333f, 0f, .334f, 1f), r(.667f, .1f, .333f, .8f))
            21 -> g(1, 5)
            22 -> g(8, 1)
            23 -> listOf(r(0f, 0f, .5f, .333f), r(.5f, 0f, .5f, .333f), r(0f, .333f, .333f, .334f), r(.333f, .333f, .334f, .334f), r(.667f, .333f, .333f, .334f), r(0f, .667f, .5f, .333f), r(.5f, .667f, .5f, .333f))
            24 -> g(2, 3)
            25 -> g(3, 2)
            26 -> g(4, 4)
            27 -> listOf(r(.333f, 0f, .334f, .25f), r(0f, .25f, .333f, .5f), r(.333f, .25f, .334f, .5f), r(.667f, .25f, .333f, .5f), r(.333f, .75f, .334f, .25f))
            28 -> g(3, 4)
            29 -> listOf(r(.1f, .2f, .8f, .6f), r(0f, 0f, .25f, .18f), r(.75f, 0f, .25f, .18f), r(0f, .82f, .25f, .18f), r(.75f, .82f, .25f, .18f))
            30 -> listOf(r(0f, 0f, .6f, .35f), r(.6f, 0f, .4f, .6f), r(.4f, .65f, .6f, .35f), r(0f, .4f, .4f, .6f), r(.3f, .3f, .4f, .4f))
            FREEFORM -> listOf(r(.1f, .15f, .8f, .7f))
            else -> emptyList()
        }
        return l.map { it.copy() }.toMutableList()
    }
}
