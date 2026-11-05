package com.colorisense.app.presentation.measurement

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.colorisense.app.presentation.ui.theme.DangerRed
import com.colorisense.app.presentation.ui.theme.SafeGreen
import com.colorisense.app.presentation.ui.theme.WarningAmber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SamplePredictScreen(
    viewModel: SamplePredictViewModel,
    onNavigateBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val savedModels by viewModel.savedCalibrations.collectAsState(initial = emptyList())

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Sample Quantification", fontWeight = FontWeight.Bold) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            // Model Selector Dropdown
            var expanded by remember { mutableStateOf(false) }
            ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                OutlinedTextField(
                    value = state.selectedModel?.title ?: "Select Active Calibration Model",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Active Calibration Curve") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                    modifier = Modifier.fillMaxWidth().menuAnchor()
                )
                ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    savedModels.forEach { model ->
                        DropdownMenuItem(
                            text = { Text("${model.title} (${model.featureName}, R²=%.3f)".format(model.rSquared)) },
                            onClick = {
                                viewModel.selectModel(model)
                                expanded = false
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            // Prediction Result Display
            state.predictedConcentration?.let { conc ->
                val (cardColor, statusText, statusIcon) = when (state.safetyStatus) {
                    SafetyStatus.SAFE -> Triple(SafeGreen, "SAFE: Below MRL Residue", Icons.Default.CheckCircle)
                    SafetyStatus.WARNING -> Triple(WarningAmber, "WARNING: Near Permissible Limit", Icons.Default.Warning)
                    SafetyStatus.DANGER -> Triple(DangerRed, "DANGER: Pesticide MRL Exceeded", Icons.Default.Warning)
                    SafetyStatus.UNKNOWN -> Triple(Color.Gray, "Status: Not Calibrated", Icons.Default.Warning)
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = cardColor.copy(alpha = 0.15f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(statusIcon, contentDescription = null, tint = cardColor, modifier = Modifier.size(48.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "%.2f µM".format(conc),
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            color = cardColor
                        )
                        Text(
                            text = "Estimated Thiram Concentration",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            color = cardColor,
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Text(
                                text = statusText,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            state.measuredStats?.let { stats ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Measured Color Metrics", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text("Mean RGB: (%.1f, %.1f, %.1f)".format(stats.meanR, stats.meanG, stats.meanB))
                        Text("R/G Ratio: %.4f".format(stats.ratioRG))
                        Text("Normalized Red (R_norm): %.4f".format(stats.rNorm))
                    }
                }
            }
        }
    }
}

