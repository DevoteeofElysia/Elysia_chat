package io.github.devoteeofelysia.companion

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.devoteeofelysia.companion.ui.AppRoot
import io.github.devoteeofelysia.companion.ui.theme.ElysiaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ElysiaTheme {
                AppRoot()
            }
        }
    }
}
