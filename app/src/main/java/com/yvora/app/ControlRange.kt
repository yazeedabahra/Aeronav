package com.yvora.app

/** Normalized region of the oriented, mirrored camera frame. */
internal data class ControlRange(
    val widthPercent: Int = 100,
    val heightPercent: Int = 100,
    val horizontalCenter: Int = 50,
    val verticalCenter: Int = 50
) {
    private fun start(span: Float, center: Int): Float =
        (center.coerceIn(0, 100) / 100f - span / 2f).coerceIn(0f, 1f - span)

    private val width = widthPercent.coerceIn(10, 100) / 100f
    private val height = heightPercent.coerceIn(10, 100) / 100f
    val left = start(width, horizontalCenter)
    val top = start(height, verticalCenter)
    val right = left + width
    val bottom = top + height

    fun mapX(x: Float) = ((x - left) / width).coerceIn(0f, 1f)
    fun mapY(y: Float) = ((y - top) / height).coerceIn(0f, 1f)

    /*
     * With the untouched full-camera range, the palm centre naturally occupies
     * only the middle portion of the image. Expand that usable motion to the
     * complete screen range. Explicitly calibrated/custom ranges already map
     * the user's comfortable extremes to 0..1, so retain only a small margin.
     */
    fun pointerX(x: Float) = pointerRange(mapX(x), widthPercent)
    fun pointerY(y: Float) = pointerRange(mapY(y), heightPercent)

    private fun pointerRange(value: Float, configuredPercent: Int): Float =
        if (configuredPercent >= 100) {
            ((value - 0.15f) / 0.70f).coerceIn(0f, 1f)
        } else {
            ((value - 0.025f) / 0.95f).coerceIn(0f, 1f)
        }
}
