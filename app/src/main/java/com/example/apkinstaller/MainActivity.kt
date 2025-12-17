package com.example.apkinstaller

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.example.apkinstaller.ui.theme.ApkInstallerTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipInputStream
import kotlin.random.Random

class MainActivity : ComponentActivity() {

    private val installStatusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999)
            val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
            
            when (status) {
                PackageInstaller.STATUS_SUCCESS -> {
                    Toast.makeText(context, "Installation Succeeded!", Toast.LENGTH_LONG).show()
                }
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                         intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    } else {
                         @Suppress("DEPRECATION")
                         intent.getParcelableExtra(Intent.EXTRA_INTENT)
                    }
                    confirmIntent?.let {
                        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(it)
                    }
                }
                else -> {
                    if (status != PackageInstaller.STATUS_PENDING_USER_ACTION) {
                        Toast.makeText(context, "Installation Status: $status $message", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        val filter = IntentFilter("com.example.apkinstaller.INSTALL_COMPLETE")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
             registerReceiver(installStatusReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
             registerReceiver(installStatusReceiver, filter)
        }

        setContent {
            ApkInstallerTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Black,
                    contentColor = Color.White
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        StarField()
                        InstallerScreen()
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(installStatusReceiver)
    }
}

@Composable
fun InstallerScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var statusText by remember { mutableStateOf("Ready to Install") }
    var isLoading by remember { mutableStateOf(false) }

    val pickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let {
            scope.launch {
                isLoading = true
                statusText = "Processing file..."
                processFile(context, it) { status ->
                    statusText = status
                }
                isLoading = false
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(statusText, style = MaterialTheme.typography.headlineSmall, color = Color.White)
        Spacer(Modifier.height(24.dp))
        
        Button(
            onClick = {
                if (hasPermissions(context)) {
                    pickerLauncher.launch(arrayOf("*/*"))
                }
            },
            enabled = !isLoading,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White,
                contentColor = Color.Black,
                disabledContainerColor = Color.Gray,
                disabledContentColor = Color.LightGray
            )
        ) {
            Text(if (isLoading) "Processing..." else "Select File (APK, XAPK, APKS)")
        }
    }
}

@Composable
fun StarField() {
    val density = LocalDensity.current
    
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val width = with(density) { maxWidth.toPx() }
        val height = with(density) { maxHeight.toPx() }
        
        if (width > 0 && height > 0) {
            val stars = remember {
                List(150) {
                    Star(
                        x = Random.nextFloat() * width,
                        y = Random.nextFloat() * height,
                        radius = Random.nextFloat() * 2f + 1f,
                        speed = Random.nextFloat() * 2f + 0.5f
                    )
                }
            }

            var time by remember { mutableLongStateOf(0L) }

            LaunchedEffect(Unit) {
                while (true) {
                    withFrameNanos {
                        time = it
                        stars.forEach { star ->
                            star.y += star.speed
                            if (star.y > height) {
                                star.y = 0f
                                star.x = Random.nextFloat() * width
                            }
                        }
                    }
                }
            }

            Canvas(modifier = Modifier.fillMaxSize()) {
                val trigger = time 
                stars.forEach { star ->
                    drawCircle(
                        color = Color.White.copy(alpha = 0.7f),
                        radius = star.radius,
                        center = Offset(star.x, star.y)
                    )
                }
            }
        }
    }
}

class Star(
    var x: Float,
    var y: Float,
    val radius: Float,
    val speed: Float
)

fun hasPermissions(context: Context): Boolean {
    // Check Storage Permission for Android 11+ (R) to handle OBBs
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        if (!Environment.isExternalStorageManager()) {
            Toast.makeText(context, "Please allow 'All Files Access' to manage OBB files", Toast.LENGTH_LONG).show()
            try {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                intent.data = Uri.parse("package:${context.packageName}")
                context.startActivity(intent)
            } catch (e: Exception) {
                val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                context.startActivity(intent)
            }
            return false
        }
    }
    // Check Install Permission
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(context, "Please allow installing unknown apps", Toast.LENGTH_LONG).show()
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
            intent.data = Uri.parse("package:${context.packageName}")
            context.startActivity(intent)
            return false
        }
    }
    return true
}

suspend fun processFile(context: Context, uri: Uri, updateStatus: (String) -> Unit) = withContext(Dispatchers.IO) {
    try {
        val contentResolver = context.contentResolver
        val cacheDir = context.externalCacheDir ?: context.cacheDir
        val tempFile = File(cacheDir, "installer_temp.file")
        
        updateStatus("Copying file to cache...")
        contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tempFile).use { output ->
                input.copyTo(output)
            }
        }

        val apks = mutableListOf<File>()
        val extractDir = File(cacheDir, "extracted")
        extractDir.deleteRecursively()
        extractDir.mkdirs()
        
        var foundSplitOrObb = false

        updateStatus("Analyzing file content...")
        try {
            ZipInputStream(FileInputStream(tempFile)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        foundSplitOrObb = true
                        val outputFile = File(extractDir, File(name).name)
                        FileOutputStream(outputFile).use { output ->
                            zis.copyTo(output)
                        }
                        apks.add(outputFile)
                    } else if (name.contains("Android/obb", ignoreCase = true) && !entry.isDirectory) {
                         foundSplitOrObb = true
                         if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()) {
                             val index = name.indexOf("Android/obb", ignoreCase = true)
                             if (index != -1) {
                                 val obbPath = name.substring(index)
                                 val target = File(Environment.getExternalStorageDirectory(), obbPath)
                                 target.parentFile?.mkdirs()
                                 updateStatus("Installing OBB: ${target.name}")
                                 FileOutputStream(target).use { output ->
                                     zis.copyTo(output)
                                 }
                             }
                         }
                    }
                    entry = zis.nextEntry
                }
            }
        } catch (e: Exception) {
            // Not a zip or failed
        }

        if (apks.isEmpty()) {
            apks.add(tempFile)
        }

        updateStatus("Preparing installation...")
        
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        val sessionId = installer.createSession(params)
        val session = installer.openSession(sessionId)
        
        try {
            for ((index, apk) in apks.withIndex()) {
                updateStatus("Streaming APK ${index + 1} of ${apks.size}...")
                FileInputStream(apk).use { input ->
                    session.openWrite("package_$index", 0, apk.length()).use { output ->
                        input.copyTo(output)
                    }
                }
            }

            val intent = Intent("com.example.apkinstaller.INSTALL_COMPLETE")
            intent.setPackage(context.packageName) // Make explicit for Android 14+
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                sessionId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            
            updateStatus("Committing installation...")
            session.commit(pendingIntent.intentSender)
            updateStatus("Install request sent! Please confirm if prompted.")
            
        } catch (e: Exception) {
            session.abandon()
            throw e
        } finally {
            session.close()
        }

    } catch (e: Exception) {
        e.printStackTrace()
        updateStatus("Error: ${e.localizedMessage}")
    }
}