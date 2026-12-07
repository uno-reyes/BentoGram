package com.bentogram.app.ui.screens.log

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Scale
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bentogram.app.domain.audio.BentoSound
import com.bentogram.app.ui.MainViewModel
import com.bentogram.app.ui.screens.scanner.ScannerScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanLogHubScreen(viewModel: MainViewModel) {
    var selectedTab by remember { mutableStateOf(0) } // 0 = Kitchen Scale, 1 = 4-Mode Scanner
    var capturedScaleGrams by remember { mutableStateOf<Double?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = {
                    selectedTab = 0
                    viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                icon = { Icon(Icons.Rounded.Scale, contentDescription = null, modifier = Modifier.size(16.dp)) }
            ) {
                Text("Kitchen Scale")
            }
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = {
                    selectedTab = 1
                    viewModel.soundEngine.play(BentoSound.SOFT_TAP)
                },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                icon = { Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp)) }
            ) {
                Text("4-Mode Scanner")
            }
        }

        if (selectedTab == 0) {
            ScaleLogScreen(
                viewModel = viewModel,
                initialGramsFromScanner = capturedScaleGrams,
                onOpenScanner = { selectedTab = 1 }
            )
        } else {
            ScannerScreen(
                viewModel = viewModel,
                onScaleGramsCaptured = { grams ->
                    capturedScaleGrams = grams
                    selectedTab = 0
                }
            )
        }
    }
}
