package com.example.refreshdrm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.example.drm.RefreshDRMSystem
import com.example.refreshdrm.ui.theme.RefreshDRMTheme
import com.example.refreshdrm.util.drm.NewRefreshDRMSystem

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RefreshDRMTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    RefreshButton(
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}

@Composable
fun RefreshButton(modifier: Modifier) {
    TextButton(
        modifier = modifier,

        onClick = {
            // Use healDrmSystem for comprehensive recovery including provisioning
            // This handles both NotProvisionedException and HAL version mismatch issues
//            RefreshDRMSystem.healDrmSystem(1)
            NewRefreshDRMSystem.refresh()
        }
    ) {
        Text(text = "Heal DRM System")
    }
}

@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    Text(
        text = "Hello $name!",
        modifier = modifier
    )
}

@Preview(showBackground = true)
@Composable
fun GreetingPreview() {
    RefreshDRMTheme {
        Greeting("Android")
    }
}