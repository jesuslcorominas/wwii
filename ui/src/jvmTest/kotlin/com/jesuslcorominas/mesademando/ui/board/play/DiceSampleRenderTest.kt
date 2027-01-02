package com.jesuslcorominas.mesademando.ui.board.play

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jesuslcorominas.mesademando.ui.onScene
import com.jesuslcorominas.mesademando.ui.theme.AppColors
import com.jesuslcorominas.mesademando.ui.theme.AppTheme
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Draws the dice of both systems, attacker and defender, at rest on several faces and in the middle of a roll, on
 * the surface of the panel: at the size of a phone of 360 dp and enlarged. The images go to `build/reports/dice`.
 */
class DiceSampleRenderTest {
    private val classic = listOf(2, 3, 3, 4, 4, 5)
    private val advanced = (0..9).toList()

    @Composable
    private fun Sheet() {
        AppTheme {
            Column(
                Modifier.fillMaxSize().background(AppColors["surface-container"]).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Line("6 caras · atacante", classic, listOf(2, 3, 4, 5), DieMaterial.DARK_BONE)
                Line("6 caras · defensor", classic, listOf(2, 3, 4, 5), DieMaterial.LIGHT_BONE)
                Line("10 caras · atacante", advanced, listOf(0, 3, 6, 7, 9), DieMaterial.DARK_BONE)
                Line("10 caras · defensor", advanced, listOf(1, 4, 5, 8, 9), DieMaterial.LIGHT_BONE)
                Text("Rodando", color = AppColors["on-surface-variant"], fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val spins = listOf(0.7f, 1.9f, 2.6f, 4.1f, 5.3f)
                    spins.forEachIndexed { i, angle ->
                        val faces = if (i < 2) classic else advanced
                        val turn =
                            Rotation.about(Vec3(0.6f, 1f, 0.3f), angle) *
                                Rotation.about(Vec3(1f, 0f, 0.2f), angle * 0.7f)
                        Die3D(
                            faces,
                            turn,
                            if (i % 2 == 0) DieMaterial.DARK_BONE else DieMaterial.LIGHT_BONE,
                            seat = 10 + i,
                            value = faces[0],
                            shift = Offset(0f, -0.06f * i),
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun Line(
        label: String,
        faces: List<Int>,
        values: List<Int>,
        material: DieMaterial,
    ) {
        Text(label.uppercase(), color = AppColors["on-surface-variant"], fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            values.forEachIndexed { seat, value ->
                val face = restingFace(faces, value, seat)
                Die3D(faces, DieMesh.of(faces.size).restRotation(face), material, seat, value)
            }
        }
    }

    private fun render(
        name: String,
        density: Float,
    ): File {
        val widthDp = 360
        val heightDp = 420
        return onScene(
            (widthDp * density).toInt(),
            (heightDp * density).toInt(),
            Density(density),
            content = { Sheet() },
        ) {
            val image = it.render(0)
            val out = File("build/reports/dice/$name.png").apply { parentFile.mkdirs() }
            out.writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            out
        }
    }

    @Test
    fun drawsTheSampleAtPhoneSizeAndEnlarged() {
        assertTrue(render("dados-360dp", 2.75f).length() > 0)
        assertTrue(render("dados-ampliados", 7f).length() > 0)
    }
}
