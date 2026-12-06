package no.kilemann.mediavault

import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
            MediaVaultTheme {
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
