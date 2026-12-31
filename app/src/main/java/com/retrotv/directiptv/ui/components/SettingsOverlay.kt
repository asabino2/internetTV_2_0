package com.retrotv.directiptv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retrotv.directiptv.model.AppConfig
import com.retrotv.directiptv.model.M3uSourceMode
import com.retrotv.directiptv.model.XmltvSourceMode
import com.retrotv.directiptv.ui.theme.RetroColors
import com.retrotv.directiptv.ui.theme.directvRaisedBevel
import com.retrotv.directiptv.ui.theme.directvSunkenBevel

/**
 * Late-1990s DIRECTV Setup / Configurações screen for choosing M3U (file or URL)
 * and XMLTV (file, URL, or automatic Dummy XMLTV).
 */
@Composable
fun SettingsOverlay(
    config: AppConfig,
    isLoading: Boolean,
    statusMessage: String?,
    errorMessage: String?,
    canDismiss: Boolean,
    onUpdateDraft: (AppConfig) -> Unit,
    onPickM3uFile: () -> Unit,
    onPickXmltvFile: () -> Unit,
    onSaveAndLoad: (AppConfig) -> Unit,
    onLoadDemo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primaryFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { primaryFocusRequester.requestFocus() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xDD0D1624))
            .padding(horizontal = 44.dp, vertical = 22.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(RetroColors.PanelGrey)
                .directvRaisedBevel(thickness = 3.dp)
                .padding(6.dp),
        ) {
            // Classic DIRECTV Navy Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(RetroColors.DirectvNavy)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "CONFIGURAÇÕES DO RECEPTOR IPTV",
                        color = RetroColors.TextWhite,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = "Configure sua lista M3U e guia XMLTV (ou use o Dummy XMLTV automático)",
                        color = RetroColors.TextMutedLight,
                        fontSize = 13.sp,
                    )
                }
                Box(
                    modifier = Modifier
                        .background(RetroColors.DirectvNavyDark)
                        .directvRaisedBevel(thickness = 1.5.dp)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "RETROTV 90s",
                        color = RetroColors.FocusGoldBright,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // SECTION 1: M3U SOURCE
                RetroSettingsSection(title = "1. LISTA DE CANAIS (ARQUIVO M3U OU URL)") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RetroChoiceButton(
                            label = "Via URL (http/https)",
                            selected = config.m3uMode == M3uSourceMode.URL,
                            onClick = { onUpdateDraft(config.copy(m3uMode = M3uSourceMode.URL)) },
                            modifier = Modifier.focusRequester(primaryFocusRequester),
                        )
                        RetroChoiceButton(
                            label = "Arquivo Local (.m3u / .m3u8)",
                            selected = config.m3uMode == M3uSourceMode.FILE,
                            onClick = { onUpdateDraft(config.copy(m3uMode = M3uSourceMode.FILE)) },
                        )
                        RetroChoiceButton(
                            label = "Canais Demo",
                            selected = config.m3uMode == M3uSourceMode.DEMO,
                            onClick = { onUpdateDraft(config.copy(m3uMode = M3uSourceMode.DEMO)) },
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    when (config.m3uMode) {
                        M3uSourceMode.URL -> {
                            Text(
                                text = "URL da playlist M3U:",
                                color = RetroColors.TextBlack,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            RetroTextInput(
                                value = config.m3uUrl,
                                onValueChange = { onUpdateDraft(config.copy(m3uUrl = it)) },
                                placeholder = "https://exemplo.com/lista.m3u",
                            )
                        }

                        M3uSourceMode.FILE -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                RetroActionButton(
                                    label = "Escolher Arquivo M3U...",
                                    highlighted = false,
                                    onClick = onPickM3uFile,
                                )
                                Text(
                                    text = config.m3uFileName.ifBlank {
                                        config.m3uFileUri.ifBlank { "Nenhum arquivo selecionado" }
                                    },
                                    color = RetroColors.DirectvNavyDark,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Ou informe o caminho local / URI manualmente:",
                                color = RetroColors.TextDark,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            RetroTextInput(
                                value = config.m3uFileUri,
                                onValueChange = { onUpdateDraft(config.copy(m3uFileUri = it)) },
                                placeholder = "/sdcard/Download/canais.m3u",
                            )
                        }

                        M3uSourceMode.DEMO -> {
                            Text(
                                text = "Usa 5 canais públicos de teste (incluindo stream HLS com múltiplos áudios e legendas para demonstração imediata).",
                                color = RetroColors.DirectvNavyDark,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                // SECTION 2: XMLTV SOURCE
                RetroSettingsSection(title = "2. GUIA DE PROGRAMAÇÃO (XMLTV OU DUMMY XMLTV)") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RetroChoiceButton(
                            label = "Dummy XMLTV (Automático)",
                            selected = config.xmltvMode == XmltvSourceMode.DUMMY,
                            onClick = { onUpdateDraft(config.copy(xmltvMode = XmltvSourceMode.DUMMY)) },
                        )
                        RetroChoiceButton(
                            label = "Via URL (.xml / .xml.gz)",
                            selected = config.xmltvMode == XmltvSourceMode.URL,
                            onClick = { onUpdateDraft(config.copy(xmltvMode = XmltvSourceMode.URL)) },
                        )
                        RetroChoiceButton(
                            label = "Arquivo Local (.xml / .gz)",
                            selected = config.xmltvMode == XmltvSourceMode.FILE,
                            onClick = { onUpdateDraft(config.copy(xmltvMode = XmltvSourceMode.FILE)) },
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    when (config.xmltvMode) {
                        XmltvSourceMode.DUMMY -> {
                            Text(
                                text = "Modo Dummy XMLTV ativo: gera automaticamente uma grade XMLTV completa de 24h para todos os canais da sua lista M3U.",
                                color = RetroColors.DirectvNavyDark,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        XmltvSourceMode.URL -> {
                            Text(
                                text = "URL do guia XMLTV (opcional — se vazio, usa Dummy XMLTV):",
                                color = RetroColors.TextBlack,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            RetroTextInput(
                                value = config.xmltvUrl,
                                onValueChange = { onUpdateDraft(config.copy(xmltvUrl = it)) },
                                placeholder = "https://exemplo.com/epg.xml.gz",
                            )
                        }

                        XmltvSourceMode.FILE -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                RetroActionButton(
                                    label = "Escolher Arquivo XMLTV...",
                                    highlighted = false,
                                    onClick = onPickXmltvFile,
                                )
                                Text(
                                    text = config.xmltvFileName.ifBlank {
                                        config.xmltvFileUri.ifBlank { "Nenhum arquivo (usará Dummy XMLTV)" }
                                    },
                                    color = RetroColors.DirectvNavyDark,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Ou informe o caminho local / URI do XMLTV:",
                                color = RetroColors.TextDark,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            RetroTextInput(
                                value = config.xmltvFileUri,
                                onValueChange = { onUpdateDraft(config.copy(xmltvFileUri = it)) },
                                placeholder = "/sdcard/Download/epg.xml",
                            )
                        }
                    }
                }

                // Status / Error Feedback
                if (isLoading || !statusMessage.isNullOrBlank() || !errorMessage.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (!errorMessage.isNullOrBlank()) Color(0xFF8B2222)
                                else RetroColors.DirectvNavyDark
                            )
                            .directvSunkenBevel(thickness = 2.dp)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = when {
                                isLoading -> "Carregando lista de canais e guia XMLTV..."
                                !errorMessage.isNullOrBlank() -> "Erro: $errorMessage"
                                else -> statusMessage.orEmpty()
                            },
                            color = RetroColors.TextWhite,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            // Bottom Action Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(RetroColors.PanelGreyDark)
                    .directvRaisedBevel(thickness = 1.5.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    RetroActionButton(
                        label = if (isLoading) "Carregando..." else "Salvar e Carregar",
                        highlighted = true,
                        enabled = !isLoading,
                        onClick = { onSaveAndLoad(config) },
                    )
                    RetroActionButton(
                        label = "Carregar Demo (Rápido)",
                        highlighted = false,
                        enabled = !isLoading,
                        onClick = onLoadDemo,
                    )
                }

                if (canDismiss) {
                    RetroActionButton(
                        label = "Voltar à TV",
                        highlighted = false,
                        enabled = !isLoading,
                        onClick = onDismiss,
                    )
                }
            }
        }
    }
}

@Composable
private fun RetroSettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFA7B0BC))
            .directvRaisedBevel(thickness = 2.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF284A78))
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                text = title,
                color = RetroColors.TextWhite,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Column(modifier = Modifier.padding(12.dp)) {
            content()
        }
    }
}

@Composable
private fun RetroChoiceButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown &&
                    (ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                ) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .background(
                when {
                    focused -> RetroColors.FocusGold
                    selected -> RetroColors.DirectvNavy
                    else -> RetroColors.PanelLightGrey
                }
            )
            .then(
                if (focused) Modifier.border(2.5.dp, RetroColors.FocusGoldBright)
                else if (selected) Modifier.directvSunkenBevel(thickness = 2.dp)
                else Modifier.directvRaisedBevel(thickness = 2.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Text(
            text = if (selected) "● $label" else label,
            color = when {
                focused -> RetroColors.TextBlack
                selected -> RetroColors.FocusGoldBright
                else -> RetroColors.TextBlack
            },
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun RetroActionButton(
    label: String,
    highlighted: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .focusable(enabled = enabled)
            .onPreviewKeyEvent { ev ->
                if (enabled && ev.type == KeyEventType.KeyDown &&
                    (ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                ) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .background(
                when {
                    !enabled -> Color(0xFF7D8590)
                    focused -> RetroColors.FocusGold
                    highlighted -> RetroColors.DirectvNavy
                    else -> RetroColors.PanelLightGrey
                }
            )
            .then(
                if (focused) Modifier.border(2.5.dp, RetroColors.FocusGoldBright)
                else Modifier.directvRaisedBevel(thickness = 2.dp)
            )
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Text(
            text = label,
            color = when {
                !enabled -> RetroColors.TextDark
                focused -> RetroColors.TextBlack
                highlighted -> RetroColors.TextWhite
                else -> RetroColors.TextBlack
            },
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

@Composable
private fun RetroTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(RetroColors.InputBackground)
            .then(
                if (focused) Modifier.border(2.5.dp, RetroColors.FocusGold)
                else Modifier.directvSunkenBevel(thickness = 2.dp)
            )
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                color = Color(0xFF6C7684),
                fontSize = 15.sp,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                color = RetroColors.TextBlack,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            cursorBrush = SolidColor(RetroColors.DirectvNavy),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused },
        )
    }
}
