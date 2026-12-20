package com.leafshell.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.github.catvod.spider.Init
import com.leafshell.app.ui.LeafShellApp
import com.leafshell.app.ui.LeafTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Init.setActivity(this)
        setContent {
            LeafTheme {
                LeafShellApp()
            }
        }
    }

    override fun onDestroy() {
        Init.setActivity(null)
        super.onDestroy()
    }
}
