package com.truelokal.barcodescanner

import androidx.compose.foundation.clickable
import org.apache.commons.validator.routines.checkdigit.EAN13CheckDigit
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductInfoScreen(
    barcode: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalContext.current.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val scope = rememberCoroutineScope()

    // Validate barcode format
    val barcodeInfo = remember(barcode) {
        validateAndFormatBarcode(barcode)
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Product Details")
                        Text(
                            text = barcodeInfo.format,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        clipboardManager.setPrimaryClip(
                            ClipData.newPlainText("Barcode", barcode)
                        )
                        // Show snackbar or toast
                    }) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
        ) {
            // Barcode Validation Status
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (barcodeInfo.isValid) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    }
                )
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (barcodeInfo.isValid) Icons.Filled.Verified else Icons.Filled.Warning,
                        contentDescription = null,
                        tint = if (barcodeInfo.isValid) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = if (barcodeInfo.isValid) "Valid Barcode" else "Invalid Barcode",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = barcodeInfo.format,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            // Barcode Display
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "SCANNED CODE",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = barcode,
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Bold,
//                        letterSpacing = 1.2.dp
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    // Quick Actions
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            ActionButton(
                                icon = Icons.Filled.Search,
                                label = "Google",
                                onClick = { searchOnline(context, barcode, "google") }
                            )
                        }
                        item {
                            ActionButton(
                                icon = Icons.Filled.ShoppingCart,
                                label = "Amazon",
                                onClick = { searchOnline(context, barcode, "amazon") }
                            )
                        }
                        item {
                            ActionButton(
                                icon = Icons.Filled.Store,
                                label = "eBay",
                                onClick = { searchOnline(context, barcode, "ebay") }
                            )
                        }
                    }
                }
            }

            // Product Information
            if (barcodeInfo.isValid) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Barcode Information",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(bottom = 16.dp)
                        )

                        InfoRow(
                            label = "Format",
                            value = barcodeInfo.format,
                            icon = Icons.Filled.QrCodeScanner
                        )
                        InfoRow(
                            label = "Length",
                            value = "${barcode.length} digits",
                            icon = Icons.Filled.Numbers
                        )
                        InfoRow(
                            label = "Country Code",
                            value = barcodeInfo.countryCode ?: "Unknown",
                            icon = Icons.Filled.Flag
                        )
                        InfoRow(
                            label = "Manufacturer",
                            value = barcodeInfo.manufacturerCode ?: "Unknown",
                            icon = Icons.Filled.Business
                        )
                        InfoRow(
                            label = "Product Code",
                            value = barcodeInfo.productCode ?: "Unknown",
                            icon = Icons.Filled.Inventory
                        )
                        InfoRow(
                            label = "Check Digit",
                            value = barcodeInfo.checkDigit ?: "Unknown",
                            icon = Icons.Filled.CheckCircle
                        )
                    }
                }

                // Additional Actions
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Text(
                        text = "Additional Actions",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    OutlinedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                searchOnline(context, "barcode lookup $barcode")
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Info, contentDescription = null)
                            Spacer(modifier = Modifier.width(16.dp))
                            Column {
                                Text("Lookup Product Database")
                                Text(
                                    "Find product in global databases",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                // Save to history or favorites
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null)
                            Spacer(modifier = Modifier.width(16.dp))
                            Text("Save to History")
                        }
                    }
                }
            } else {
                // Invalid barcode message
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Invalid Barcode Format",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "The scanned barcode does not match expected format for ${barcodeInfo.format}. " +
                                    "This could be due to scanning errors or incorrect barcode type.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

data class BarcodeInfo(
    val format: String,
    val isValid: Boolean,
    val countryCode: String? = null,
    val manufacturerCode: String? = null,
    val productCode: String? = null,
    val checkDigit: String? = null
)

fun validateAndFormatBarcode(barcode: String): BarcodeInfo {
    return when {
        barcode.matches(Regex("\\d{13}")) -> {
            val isValid = EAN13CheckDigit.EAN13_CHECK_DIGIT.isValid(barcode)
            BarcodeInfo(
                format = "EAN-13",
                isValid = isValid,
                countryCode = barcode.substring(0, 3),
                manufacturerCode = barcode.substring(3, 8),
                productCode = barcode.substring(8, 12),
                checkDigit = barcode.substring(12)
            )
        }
        barcode.matches(Regex("\\d{8}")) -> {
            val isValid = isValidEAN8(barcode)

            BarcodeInfo(
                format = "EAN-8",
                isValid = isValid,
                countryCode = barcode.substring(0, 3),
                productCode = barcode.substring(3, 7),
                checkDigit = barcode.substring(7)
            )
        }
        barcode.matches(Regex("\\d{12}")) -> {
            val isValid = isValidUPCA(barcode)

            BarcodeInfo(
                format = "UPC-A",
                isValid = isValid,
                manufacturerCode = barcode.substring(0, 6),
                productCode = barcode.substring(6, 11),
                checkDigit = barcode.substring(11)
            )
        }
        barcode.matches(Regex("\\d{7,8}")) -> {
            BarcodeInfo(
                format = "UPC-E",
                isValid = true, // UPC-E validation is complex
                checkDigit = if (barcode.length == 8) barcode.substring(7) else null
            )
        }
        barcode.matches(Regex("[\\w\\d\\s\\-]+")) -> {
            BarcodeInfo(
                format = "Code 128/39/93",
                isValid = true,
                productCode = barcode
            )
        }
        else -> {
            BarcodeInfo(
                format = "Unknown",
                isValid = false
            )
        }
    }
}

@Composable
fun ActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(label)
    }
}

@Composable
fun InfoRow(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

private fun searchOnline(context: Context, barcode: String, site: String = "") {
    val searchUrl = when (site.lowercase()) {
        "amazon" -> "https://www.amazon.com/s?k=$barcode&tag=barcodeapp-20"
        "ebay" -> "https://www.ebay.com/sch/i.html?_nkw=$barcode"
        "google" -> "https://www.google.com/search?q=product+$barcode+barcode"
        else -> "https://www.google.com/search?q=$barcode+product"
    }

    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(searchUrl))
        context.startActivity(intent)
    } catch (e: Exception) {
        // Handle exception
    }
}

fun isValidUPCA(code: String): Boolean {
    if (!code.matches(Regex("\\d{12}"))) return false

    val digits = code.map { it - '0' }

    val sumOdd = digits[0] + digits[2] + digits[4] +
            digits[6] + digits[8] + digits[10]

    val sumEven = digits[1] + digits[3] + digits[5] +
            digits[7] + digits[9]

    val total = (sumOdd * 3) + sumEven
    val checkDigit = (10 - (total % 10)) % 10

    return checkDigit == digits[11]
}

fun isValidEAN8(code: String): Boolean {
    if (!code.matches(Regex("\\d{8}"))) return false

    val digits = code.map { it - '0' }

    val sumOdd = digits[0] + digits[2] + digits[4] + digits[6]
    val sumEven = digits[1] + digits[3] + digits[5]

    val total = (sumOdd * 3) + sumEven
    val checkDigit = (10 - (total % 10)) % 10

    return checkDigit == digits[7]
}
