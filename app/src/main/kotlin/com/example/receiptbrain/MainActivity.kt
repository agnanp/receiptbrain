package com.example.receiptbrain

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.receiptbrain.ui.navigation.ReceiptBrainApp
import com.example.receiptbrain.ui.theme.ReceiptBrainTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as ReceiptBrainApplication
        val forceSimulated = intent?.getStringExtra(EXTRA_INFERENCE_MODE)
            ?.equals("fake", ignoreCase = true) == true

        setContent {
            ReceiptBrainTheme {
                ReceiptBrainApp(
                    app = app,
                    forceSimulatedFromIntent = forceSimulated
                )
            }
        }
    }

    companion object {
        const val EXTRA_INFERENCE_MODE = "inference_mode"
    }
}
