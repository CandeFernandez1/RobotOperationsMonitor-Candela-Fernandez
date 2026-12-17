package ar.edu.dai.robotmonitor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ar.edu.dai.robotmonitor.presentation.RobotScreen
import ar.edu.dai.robotmonitor.presentation.RobotViewModel

class MainActivity : ComponentActivity() {
    private val model: RobotViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF174C72))) {
                RobotScreen(
                    state = state,
                    onRefresh = model::refresh,
                    onSearch = model::setSearch,
                    onCriticalOnly = model::setCriticalOnly,
                    onRequestOperation = model::requestOperation,
                    onConsultOperator = model::consultOperator
                )
            }
        }
    }
}
