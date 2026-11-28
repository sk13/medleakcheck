package org.medleakcheck.record

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import org.medleakcheck.record.ui.navigation.MedLeakCheckRoot
import org.medleakcheck.record.ui.theme.MedLeakCheckTheme

/** Single activity: everything else is Compose + Navigation-Compose. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as MedLeakCheckApp).container
        setContent {
            MedLeakCheckTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    MedLeakCheckRoot(container)
                }
            }
        }
    }
}
