package com.pokemetrics.app.capturas

import android.app.Application
import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.columns.ColumnsScreen
import com.pokemetrics.app.ui.detail.DetailScreen
import com.pokemetrics.app.ui.filters.FiltersScreen
import com.pokemetrics.app.ui.list.ListScreen
import com.pokemetrics.app.ui.theme.PokemetricsTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Las pantallas de la app, dibujadas de verdad (Robolectric) y guardadas como
 * imágenes en build/capturas: el robot de GitHub las sube a la rama
 * "capturas" para que Claude pueda VER el diseño antes de entregarlo. No
 * comprueban nada: solo dibujan.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class CapturasTest {
    @get:Rule
    val compose = createComposeRule()

    private val out = File("build/capturas").apply { mkdirs() }

    /** El ViewModel de la app, con los datos ya cargados. */
    private fun vm(): DexViewModel {
        val vm = DexViewModel(ApplicationProvider.getApplicationContext<Application>())
        val end = System.currentTimeMillis() + 60_000
        while (vm.results.value.isEmpty()) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25)
            check(System.currentTimeMillis() < end) { "Los datos no se han cargado" }
        }
        return vm
    }

    private fun screen(dark: Boolean, fontScale: Float = 1f, content: @Composable () -> Unit) {
        if (dark) RuntimeEnvironment.setQualifiers("+night")
        if (fontScale != 1f) RuntimeEnvironment.setFontScale(fontScale)
        compose.setContent { PokemetricsTheme { content() } }
    }

    /** Espera a que se asiente (y a que lleguen las imágenes, si llegan) y guarda la captura. */
    private fun shot(name: String) {
        repeat(20) {
            Thread.sleep(100)
            compose.waitForIdle()
        }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun lista() {
        val vm = vm()
        screen(dark = false) { ListScreen(vm, {}, {}, {}) }
        shot("01-lista-claro")
    }

    @Test
    fun listaOscuro() {
        val vm = vm()
        screen(dark = true) { ListScreen(vm, {}, {}, {}) }
        shot("02-lista-oscuro")
    }

    @Test
    fun listaLetraGrande() {
        val vm = vm()
        screen(dark = true, fontScale = 1.3f) { ListScreen(vm, {}, {}, {}) }
        shot("03-lista-letra-grande")
    }

    @Test
    fun filtros() {
        val vm = vm()
        screen(dark = true) { FiltersScreen(vm) {} }
        shot("10-filtros")
    }

    @Test
    @Config(qualifiers = "w411dp-h2400dp-xxhdpi")
    fun filtrosLargo() {
        val vm = vm()
        screen(dark = true) { FiltersScreen(vm) {} }
        shot("11-filtros-largo")
    }

    @Test
    fun ficha() {
        val vm = vm()
        screen(dark = true) { DetailScreen(vm, 6, {}, {}) }
        shot("20-ficha-charizard")
    }

    @Test
    @Config(qualifiers = "w411dp-h2400dp-xxhdpi")
    fun fichaLarga() {
        val vm = vm()
        screen(dark = false) { DetailScreen(vm, 644, {}, {}) }
        shot("21-ficha-zekrom-larga")
    }

    @Test
    fun columnas() {
        val vm = vm()
        screen(dark = true) { ColumnsScreen(vm) {} }
        shot("30-columnas")
    }
}
