package com.classicfy.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.classicfy.app.session.AppSessionHolder
import com.classicfy.app.ui.navigation.ClassicFyApp
import com.classicfy.app.ui.theme.ClassicFyTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // One session per process: activity recreation reuses it instead of signing in again.
        val session = AppSessionHolder.get(applicationContext)
        setContent {
            ClassicFyTheme {
                ClassicFyApp(session = session)
            }
        }
    }
}
