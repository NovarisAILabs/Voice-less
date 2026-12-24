package com.example

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONObject
import org.json.JSONTokener
import java.net.URLEncoder

class AuroraBrowserActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { AuroraBrowserScreen(onClose = ::finish) } }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun AuroraBrowserScreen(onClose: () -> Unit) {
    var address by remember { mutableStateOf("") }
    var currentUrl by remember { mutableStateOf("") }
    var pageTitle by remember { mutableStateOf("AURORA Browser") }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var assistantCommand by remember { mutableStateOf("") }
    var assistantResult by remember { mutableStateOf("I can read the visible page, click a named link/button, or fill a named non-sensitive field. Every page action asks you first.") }
    var pendingCommand by remember { mutableStateOf<AuroraBrowserCommand?>(null) }

    fun navigate(raw: String) {
        val input = raw.trim()
        if (input.isBlank()) return
        val target = when {
            input.startsWith("https://", true) || input.startsWith("http://", true) -> input
            input.contains(" ") || !input.contains(".") ->
                "https://www.google.com/search?q=" + URLEncoder.encode(input, "UTF-8")
            else -> "https://$input"
        }
        if (!target.startsWith("https://", true) && !target.startsWith("http://", true)) {
            assistantResult = "Only web addresses (HTTP or HTTPS) are supported."
            return
        }
        address = target
        currentUrl = target
        webView?.loadUrl(target)
    }

    fun decodeJsResult(raw: String?): String =
        runCatching { JSONTokener(raw ?: "null").nextValue() as? String }
            .getOrNull().orEmpty()

    fun executeConfirmed(command: AuroraBrowserCommand) {
        val view = webView ?: return
        when (command) {
            AuroraBrowserCommand.ReadPage -> {
                view.evaluateJavascript(
                    "(function(){return document.body ? document.body.innerText.slice(0,12000) : 'No readable page content';})()"
                ) { raw ->
                    assistantResult = decodeJsResult(raw).ifBlank { "This page did not expose readable text." }
                }
            }
            is AuroraBrowserCommand.Click -> {
                val label = JSONObject.quote(command.label)
                val script = """
                    (function(){
                      const wanted=$label;
                      const visible=e=>{const r=e.getBoundingClientRect(),s=getComputedStyle(e);return r.width>0&&r.height>0&&s.visibility!=='hidden'&&s.display!=='none';};
                      const nodes=[...document.querySelectorAll('a,button,[role="button"]')].filter(visible);
                      const norm=s=>(s||'').replace(/\\s+/g,' ').trim().toLowerCase();
                      const el=nodes.find(e=>norm(e.innerText||e.getAttribute('aria-label')||e.title)===norm(wanted))
                        || nodes.find(e=>norm(e.innerText||e.getAttribute('aria-label')||e.title).includes(norm(wanted)));
                      if(!el)return 'No visible link or button matched: '+wanted;
                      if(el.tagName==='BUTTON'&&(el.type||'').toLowerCase()==='submit')return 'I did not submit the form. Choose a non-submit control instead.';
                      el.click();return 'Activated: '+(el.innerText||el.getAttribute('aria-label')||wanted).trim().slice(0,120);
                    })()
                """.trimIndent()
                view.evaluateJavascript(script) { raw ->
                    assistantResult = decodeJsResult(raw).ifBlank { "The page did not confirm that action." }
                    canGoBack = view.canGoBack()
                    canGoForward = view.canGoForward()
                }
            }
            is AuroraBrowserCommand.Fill -> {
                val field = JSONObject.quote(command.field)
                val value = JSONObject.quote(command.value)
                val script = """
                    (function(){
                      const wanted=$field, nextValue=$value;
                      const visible=e=>{const r=e.getBoundingClientRect(),s=getComputedStyle(e);return r.width>0&&r.height>0&&s.visibility!=='hidden'&&s.display!=='none';};
                      const nodes=[...document.querySelectorAll('input:not([type="password"]):not([type="file"]):not([type="hidden"]),textarea,select')]
                        .filter(e=>visible(e)&&!e.disabled&&!e.readOnly);
                      const labelFor=e=>{const id=e.id;const l=id?document.querySelector('label[for="'+CSS.escape(id)+'"]'):null;return [e.name,e.placeholder,e.getAttribute('aria-label'),l?.innerText].filter(Boolean).join(' ');};
                      const norm=s=>(s||'').trim().toLowerCase();
                      const el=nodes.find(e=>norm(labelFor(e))===norm(wanted))||nodes.find(e=>norm(labelFor(e)).includes(norm(wanted)));
                      if(!el)return 'No visible editable non-password field matched: '+wanted;
                      if(el.tagName==='SELECT'){const option=[...el.options].find(o=>norm(o.text)===norm(nextValue)||norm(o.value)===norm(nextValue));if(!option)return 'No matching option was found.';el.value=option.value;}
                      else {const proto=el.tagName==='TEXTAREA'?HTMLTextAreaElement.prototype:HTMLInputElement.prototype;const setter=Object.getOwnPropertyDescriptor(proto,'value')?.set;if(setter)setter.call(el,nextValue);else el.value=nextValue;}
                      el.dispatchEvent(new Event('input',{bubbles:true}));el.dispatchEvent(new Event('change',{bubbles:true}));
                      return 'Filled '+wanted+'. I have not submitted the form.';
                    })()
                """.trimIndent()
                view.evaluateJavascript(script) { raw -> assistantResult = decodeJsResult(raw).ifBlank { "The page did not confirm the field update." } }
            }
        }
    }

    fun submitAssistantCommand() {
        val parsed = AuroraBrowserCommandParser.parse(assistantCommand)
        if (parsed == null) {
            assistantResult = "Try: read page · click Continue · fill Email with your text"
            return
        }
        assistantCommand = ""
        when (parsed) {
            AuroraBrowserCommand.ReadPage -> executeConfirmed(parsed)
            is AuroraBrowserCommand.Click, is AuroraBrowserCommand.Fill -> pendingCommand = parsed
        }
    }

    BackHandler(enabled = canGoBack) { webView?.goBack() }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Close browser") }
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                BasicTextField(
                    value = address,
                    onValueChange = { address = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)
                )
            }
            IconButton(onClick = { navigate(address) }) { Text("Go", style = MaterialTheme.typography.labelMedium) }
            IconButton(onClick = { webView?.reload() }) { Icon(Icons.Default.Refresh, contentDescription = "Reload") }
        }
        Text(
            text = pageTitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 3.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.javaScriptCanOpenWindowsAutomatically = false
                    settings.setSupportMultipleWindows(false)
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    settings.safeBrowsingEnabled = true
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val scheme = request.url.scheme?.lowercase()
                            return scheme != "https" && scheme != "http"
                        }
                        override fun onPageFinished(view: WebView, url: String) {
                            currentUrl = url
                            address = url
                            canGoBack = view.canGoBack()
                            canGoForward = view.canGoForward()
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onReceivedTitle(view: WebView, title: String?) {
                            pageTitle = title?.take(100)?.ifBlank { "AURORA Browser" } ?: "AURORA Browser"
                        }
                    }
                    webView = this
                    if (currentUrl.isNotBlank()) loadUrl(currentUrl)
                }
            },
            update = { webView = it }
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("AURORA PAGE ASSISTANT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = assistantCommand,
                        onValueChange = { assistantCommand = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = { Text("Read page, click Continue, fill Email with…") }
                    )
                    Button(onClick = ::submitAssistantCommand, enabled = assistantCommand.isNotBlank()) { Text("Ask") }
                }
                Text(
                    assistantResult,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(enabled = canGoBack, onClick = { webView?.goBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    IconButton(enabled = canGoForward, onClick = { webView?.goForward() }) {
                        Icon(Icons.Default.ArrowForward, contentDescription = "Forward")
                    }
                    Text("Actions require confirmation · forms are never submitted", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }

    val confirmation = pendingCommand
    if (confirmation != null) {
        val message = when (confirmation) {
            is AuroraBrowserCommand.Click -> "AURORA will activate the visible link or non-submit button labelled “${confirmation.label}”. Continue?"
            is AuroraBrowserCommand.Fill -> "AURORA will enter the supplied text into the visible field “${confirmation.field}”. It will not submit the form. Continue?"
            AuroraBrowserCommand.ReadPage -> "Read the visible page text?"
        }
        AlertDialog(
            onDismissRequest = { pendingCommand = null },
            title = { Text("Confirm page action") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = {
                    pendingCommand = null
                    executeConfirmed(confirmation)
                }) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { pendingCommand = null }) { Text("Cancel") }
            }
        )
    }
}
