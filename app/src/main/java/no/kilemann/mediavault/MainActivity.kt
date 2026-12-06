package no.kilemann.mediavault

import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import no.kilemann.mediavault.ui.skinStyle
import android.graphics.Color as AColor
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import no.kilemann.mediavault.data.MediaViewModel
import no.kilemann.mediavault.ui.AppRoot
import no.kilemann.mediavault.ui.MediaVaultTheme

class MainActivity : ComponentActivity() {

    private val vm: MediaViewModel by viewModels()

    // Lytter bare mens appen er synlig (registreres i onResume, fjernes i onPause).
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            vm.onMediaChanged()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val skin by vm.skin.collectAsStateWithLifecycle()
            // Statuslinje-ikoner: mørke på lyst skin, lyse ellers.
            LaunchedEffect(skin) {
                val light = skinStyle(skin).light
                val bar = if (light) SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT)
                else SystemBarStyle.dark(AColor.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
            }
            MediaVaultTheme(skin) {
                Box(Modifier.fillMaxSize()) { AppRoot(vm) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        contentResolver.registerContentObserver(
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), true, observer,
        )
        vm.onResume()
        vm.resetUpdate()
        vm.autoCheckForUpdate(BuildConfig.VERSION_NAME)
    }

    override fun onPause() {
        contentResolver.unregisterContentObserver(observer)
        super.onPause()
    }
}
