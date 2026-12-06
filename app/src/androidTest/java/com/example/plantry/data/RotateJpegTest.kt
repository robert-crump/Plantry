package com.example.plantry.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

@RunWith(AndroidJUnit4::class)
class RotateJpegTest {

    /** 300 × 400, red in the top left corner, white elsewhere. */
    private val page: ByteArray = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).run {
        eraseColor(Color.WHITE)
        for (x in 0 until 100) for (y in 0 until 100) setPixel(x, y, Color.RED)
        ByteArrayOutputStream().also { compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray()
    }

    @Test
    fun quarterTurn_isClockwise() {
        val turned = decode(rotateJpeg(page, 1))

        assertEquals(400, turned.width)
        assertEquals(300, turned.height)
        // Clockwise, the top left corner goes to the top right.
        assertEquals(Color.RED, near(turned.getPixel(350, 50)))
        assertEquals(Color.WHITE, near(turned.getPixel(50, 50)))
    }

    @Test
    fun fourTurns_areNone() {
        assertSame(page, rotateJpeg(page, 4))
    }

    private fun decode(bytes: ByteArray) = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)

    /** Red or white, whichever the JPEG pixel is closer to. */
    private fun near(pixel: Int) = if (Color.green(pixel) < 128) Color.RED else Color.WHITE
}
