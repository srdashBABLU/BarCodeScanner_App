package com.truelokal.barcodescanner


import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

@Composable
fun BarcodeScannerAppTheme(content: @Composable () -> Unit) {
    MaterialTheme(content = content)
}

@Composable
fun AppNavigation() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = "scanner"
    ) {
        composable("scanner") {
            ScannerScreen(
                onBarcodeScanned = { barcode ->
                    navController.navigate("product/$barcode")
                }
            )
        }
        composable(
            "product/{barcode}",
            arguments = listOf(navArgument("barcode") { type = NavType.StringType })
        ) { backStackEntry ->
            val barcode = backStackEntry.arguments?.getString("barcode") ?: ""
            ProductInfoScreen(
                barcode = barcode,
                onBack = { navController.popBackStack() }
            )
        }
    }
}