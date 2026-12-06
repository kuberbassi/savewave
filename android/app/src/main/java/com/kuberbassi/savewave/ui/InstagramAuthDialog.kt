package com.kuberbassi.savewave.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kuberbassi.savewave.ui.components.PulsingDot
import com.kuberbassi.savewave.ui.components.SlimProgressBar
import com.kuberbassi.savewave.ui.theme.BrandRed
import com.kuberbassi.savewave.ui.theme.ChamferCardShape
import com.kuberbassi.savewave.ui.theme.InkBlack
import com.kuberbassi.savewave.ui.theme.JetBrainsMono
import com.kuberbassi.savewave.ui.theme.PanelDark
import java.io.File

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InstagramAuthDialog(
    cookieFile: File,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit,
) {
    var pageLoading by remember { mutableStateOf(true) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.86f)
                .clip(ChamferCardShape)
                .background(PanelDark)
                .border(2.dp, BrandRed, ChamferCardShape)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BrandRed)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PulsingDot(color = InkBlack, size = 8.dp)
                    Text(
                        text = "ON-DEVICE INSTAGRAM LOGIN",
                        color = InkBlack,
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 1.sp,
                    )
                }

                Box(
                    modifier = Modifier
                        .background(InkBlack)
                        .clickable { onDismiss() }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "CLOSE",
                        color = Color.White,
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                    )
                }
            }

            if (pageLoading) {
                SlimProgressBar(progress = null)
            }

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                pageLoading = false
                                val rawCookies = CookieManager.getInstance()
                                    .getCookie("https://www.instagram.com/") ?: return
                                val pairs = rawCookies.split(";")
                                    .mapNotNull { entry ->
                                        val idx = entry.indexOf('=')
                                        if (idx > 0) {
                                            entry.substring(0, idx).trim() to entry.substring(idx + 1).trim()
                                        } else null
                                    }
                                if (pairs.any { it.first == "sessionid" && it.second.isNotBlank() }) {
                                    val expires = (System.currentTimeMillis() / 1000L) + 86400L * 365L
                                    val lines = buildString {
                                        appendLine("# Netscape HTTP Cookie File")
                                        appendLine("# Generated by Savewave")
                                        for ((k, v) in pairs) {
                                            appendLine(".instagram.com\tTRUE\t/\tTRUE\t$expires\t$k\t$v")
                                        }
                                    }
                                    cookieFile.writeText(lines)
                                    onSuccess()
                                }
                            }
                        }
                        loadUrl("https://www.instagram.com/accounts/login/")
                    }
                },
            )
        }
    }
}
