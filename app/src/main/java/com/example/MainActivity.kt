package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.screens.BatchProcessingScreen
import com.example.ui.screens.CompressPdfScreen
import com.example.ui.screens.DocumentEditorScreen
import com.example.ui.screens.DocumentScannerScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImageToTextScreen
import com.example.ui.screens.PageReorganizerScreen
import com.example.ui.screens.PdfConverterScreen
import com.example.ui.screens.PdfToImagesScreen
import com.example.ui.screens.PdfToTextScreen
import com.example.ui.screens.QrGeneratorScreen
import com.example.ui.screens.QrScannerScreen
import com.example.ui.screens.UrlShortenerScreen
import com.example.ui.screens.ViewerScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.PdfViewModel
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

class MainActivity : ComponentActivity() {

    private val viewModel: PdfViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val isDarkModeState by viewModel.isDarkMode.collectAsStateWithLifecycle()
            val useDarkTheme = isDarkModeState ?: isSystemInDarkTheme()

            MyApplicationTheme(darkTheme = useDarkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    PdfAppNavigation(viewModel = viewModel)
                }
            }
        }
    }
}

@Composable
fun PdfAppNavigation(viewModel: PdfViewModel) {
    val navController = rememberNavController()

    val navigateToViewer: (String) -> Unit = { path ->
        val encoded = URLEncoder.encode(path, StandardCharsets.UTF_8.toString())
        navController.navigate("viewer/$encoded")
    }

    NavHost(
        navController = navController,
        startDestination = "home"
    ) {
        composable("home") {
            HomeScreen(
                viewModel = viewModel,
                onNavigateToEditor = { navController.navigate("editor") },
                onNavigateToReorganizer = { navController.navigate("reorganizer") },
                onNavigateToCompress = { navController.navigate("compress") },
                onNavigateToPdfToImages = { navController.navigate("pdf_to_images") },
                onNavigateToConverter = { navController.navigate("convert_pdf") },
                onNavigateToBatch = { navController.navigate("batch") },
                onNavigateToHistory = { navController.navigate("history") },
                onNavigateToViewer = navigateToViewer,
                onNavigateToDocScanner = { navController.navigate("doc_scanner") },
                onNavigateToImageToText = { navController.navigate("image_to_text") },
                onNavigateToPdfToTxt = { navController.navigate("pdf_to_txt") },
                onNavigateToQrScanner = { navController.navigate("qr_scanner") },
                onNavigateToQrGenerator = { prefill ->
                    if (!prefill.isNullOrBlank()) {
                        viewModel.setQrInputText(prefill)
                    }
                    navController.navigate("qr_generator")
                },
                onNavigateToUrlShortener = { navController.navigate("url_shortener?url=") }
            )
        }

        composable("doc_scanner") {
            DocumentScannerScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateToViewer = navigateToViewer,
                onNavigateToPdfToTxt = {
                    val scannedFile = viewModel.scannedDocFile.value
                    if (scannedFile != null && scannedFile.exists()) {
                        viewModel.setPdfToTxtSourceFile(scannedFile)
                    }
                    navController.navigate("pdf_to_txt")
                }
            )
        }

        composable("image_to_text") {
            ImageToTextScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateToViewer = navigateToViewer
            )
        }

        composable("pdf_to_txt") {
            PdfToTextScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateToViewer = navigateToViewer
            )
        }

        composable("qr_scanner") {
            QrScannerScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateToViewer = navigateToViewer,
                onNavigateToQrGenerator = { raw ->
                    viewModel.setQrInputText(raw)
                    navController.navigate("qr_generator")
                },
                onNavigateToUrlShortener = { rawUrl ->
                    val encoded = URLEncoder.encode(rawUrl, StandardCharsets.UTF_8.toString())
                    navController.navigate("url_shortener?url=$encoded")
                }
            )
        }

        composable("qr_generator") {
            QrGeneratorScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateToViewer = navigateToViewer
            )
        }

        composable(
            route = "url_shortener?url={encodedUrl}",
            arguments = listOf(
                navArgument("encodedUrl") {
                    type = NavType.StringType
                    defaultValue = ""
                }
            )
        ) { backStackEntry ->
            val encoded = backStackEntry.arguments?.getString("encodedUrl").orEmpty()
            val decoded = if (encoded.isNotBlank()) {
                URLDecoder.decode(encoded, StandardCharsets.UTF_8.toString())
            } else {
                null
            }
            UrlShortenerScreen(
                viewModel = viewModel,
                initialUrl = decoded,
                onBack = { navController.popBackStack() },
                onNavigateToQrGenerator = { shortUrl ->
                    viewModel.setQrInputText(shortUrl)
                    navController.navigate("qr_generator")
                }
            )
        }

        composable("batch") {
            BatchProcessingScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateToViewer = navigateToViewer
            )
        }

        composable("pdf_to_images") {
            PdfToImagesScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateToViewer = navigateToViewer
            )
        }

        composable("compress") {
            CompressPdfScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateToViewer = navigateToViewer
            )
        }

        composable("editor") {
            DocumentEditorScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateToViewer = navigateToViewer
            )
        }

        composable("reorganizer") {
            PageReorganizerScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateToViewer = navigateToViewer
            )
        }

        composable("history") {
            HistoryScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateToViewer = navigateToViewer
            )
        }

        composable("convert_pdf") {
            PdfConverterScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateToViewer = navigateToViewer
            )
        }

        composable(
            route = "viewer/{encodedPath}",
            arguments = listOf(navArgument("encodedPath") { type = NavType.StringType })
        ) { backStackEntry ->
            val encodedPath = backStackEntry.arguments?.getString("encodedPath") ?: ""
            val decodedPath = URLDecoder.decode(encodedPath, StandardCharsets.UTF_8.toString())
            ViewerScreen(
                filePath = decodedPath,
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateToConverter = { navController.navigate("convert_pdf") },
                onNavigateToReorganizer = { navController.navigate("reorganizer") },
                onNavigateToEditor = { navController.navigate("editor") }
            )
        }
    }
}
