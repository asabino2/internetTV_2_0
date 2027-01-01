package com.retrotv.directiptv.ui.components

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retrotv.directiptv.R
import com.retrotv.directiptv.i18n.AppLanguage
import com.retrotv.directiptv.i18n.LocalAppStrings
import com.retrotv.directiptv.model.AppConfig
import com.retrotv.directiptv.model.M3uSourceMode
import com.retrotv.directiptv.model.XmltvSourceMode
import com.retrotv.directiptv.ui.theme.RetroColors
import com.retrotv.directiptv.ui.theme.directvRaisedBevel
import com.retrotv.directiptv.ui.theme.directvSunkenBevel

/**
 * Late-1990s DIRECTV Setup / Settings screen for choosing M3U (file or URL),
 * XMLTV (file, URL, or automatic Dummy XMLTV), reloading lists, and picking app language.
 */
@Composable
fun SettingsOverlay(
    config: AppConfig,
    activeLanguage: AppLanguage,
    isLoading: Boolean,
    statusMessage: String?,
    errorMessage: String?,
    canDismiss: Boolean,
    canReload: Boolean,
    onUpdateDraft: (AppConfig) -> Unit,
    onPickM3uFile: () -> Unit,
    onPickXmltvFile: () -> Unit,
    onSaveAndLoad: (AppConfig) -> Unit,
    onLoadDemo: () -> Unit,
    onReloadList: () -> Unit,
    onOpenPlaylistManager: () -> Unit,
    onOpenLanguageSelector: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val primaryFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { primaryFocusRequester.requestFocus() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xDD0D1624))
            .padding(horizontal = 36.dp, vertical = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(RetroColors.PanelGrey)
                .directvRaisedBevel(thickness = 3.dp)
                .padding(6.dp),
        ) {
            // Classic DIRECTV Navy Header with Internet TV Neo Logo
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(RetroColors.DirectvNavy)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color.White)
                            .directvSunkenBevel(thickness = 1.5.dp)
                            .padding(3.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.app_logo),
                            contentDescription = "Internet TV Neo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Column {
                        Text(
                            text = strings.settingsHeaderTitle,
                            color = RetroColors.TextWhite,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = strings.settingsHeaderSubtitle,
                            color = RetroColors.TextMutedLight,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .background(RetroColors.DirectvNavyDark)
                        .directvRaisedBevel(thickness = 1.5.dp)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "INTERNET TV NEO  •  v1.0.0",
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
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // ACTIVE PLAYLIST PROFILE BAR + MANAGE PLAYLISTS BUTTON
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFA7B0BC))
                        .directvRaisedBevel(thickness = 2.dp)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val activeName = config.activeProfile?.name?.takeIf { it.isNotBlank() }
                        ?: strings.playlistNoneSelected
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${strings.playlistActiveLabel}: $activeName",
                            color = RetroColors.DirectvNavyDark,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = strings.formatPlaylistSavedCount(config.profiles.size),
                            color = RetroColors.TextDark,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    RetroActionButton(
                        label = "${strings.managePlaylistsBtn} (${config.profiles.size})",
                        highlighted = true,
                        enabled = !isLoading,
                        onClick = onOpenPlaylistManager,
                        modifier = Modifier.focusRequester(primaryFocusRequester),
                    )
                }

                // SECTION 1: M3U SOURCE
                RetroSettingsSection(title = strings.sectionM3uTitle) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RetroChoiceButton(
                            label = strings.modeUrl,
                            selected = config.m3uMode == M3uSourceMode.URL,
                            onClick = { onUpdateDraft(config.copy(m3uMode = M3uSourceMode.URL)) },
                        )
                        RetroChoiceButton(
                            label = strings.modeLocalFile,
                            selected = config.m3uMode == M3uSourceMode.FILE,
                            onClick = { onUpdateDraft(config.copy(m3uMode = M3uSourceMode.FILE)) },
                        )
                        RetroChoiceButton(
                            label = strings.modeDemo,
                            selected = config.m3uMode == M3uSourceMode.DEMO,
                            onClick = { onUpdateDraft(config.copy(m3uMode = M3uSourceMode.DEMO)) },
                        )
                    }

                    Spacer(modifier = Modifier.height(9.dp))

                    when (config.m3uMode) {
                        M3uSourceMode.URL -> {
                            Text(
                                text = strings.m3uUrlLabel,
                                color = RetroColors.TextBlack,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            RetroTextInput(
                                value = config.m3uUrl,
                                onValueChange = { onUpdateDraft(config.copy(m3uUrl = it)) },
                                placeholder = "https://example.com/playlist.m3u",
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.urlUsernameLabel,
                                        color = RetroColors.TextDark,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    RetroTextInput(
                                        value = config.m3uUsername,
                                        onValueChange = { onUpdateDraft(config.copy(m3uUsername = it)) },
                                        placeholder = strings.urlUsernamePlaceholder,
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.urlPasswordLabel,
                                        color = RetroColors.TextDark,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    RetroTextInput(
                                        value = config.m3uPassword,
                                        onValueChange = { onUpdateDraft(config.copy(m3uPassword = it)) },
                                        placeholder = strings.urlPasswordPlaceholder,
                                        isPassword = true,
                                    )
                                }
                            }
                        }

                        M3uSourceMode.FILE -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                RetroActionButton(
                                    label = strings.pickM3uFileBtn,
                                    highlighted = false,
                                    onClick = onPickM3uFile,
                                )
                                Text(
                                    text = config.m3uFileName.ifBlank {
                                        config.m3uFileUri.ifBlank { strings.noFileSelected }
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
                                text = strings.manualPathLabel,
                                color = RetroColors.TextDark,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            RetroTextInput(
                                value = config.m3uFileUri,
                                onValueChange = { onUpdateDraft(config.copy(m3uFileUri = it)) },
                                placeholder = "/sdcard/Download/channels.m3u",
                            )
                        }

                        M3uSourceMode.DEMO -> {
                            Text(
                                text = strings.demoModeDescription,
                                color = RetroColors.DirectvNavyDark,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                // SECTION 2: XMLTV SOURCE
                RetroSettingsSection(title = strings.sectionXmltvTitle) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RetroChoiceButton(
                            label = strings.modeDummyXmltv,
                            selected = config.xmltvMode == XmltvSourceMode.DUMMY,
                            onClick = { onUpdateDraft(config.copy(xmltvMode = XmltvSourceMode.DUMMY)) },
                        )
                        RetroChoiceButton(
                            label = strings.modeXmltvUrl,
                            selected = config.xmltvMode == XmltvSourceMode.URL,
                            onClick = { onUpdateDraft(config.copy(xmltvMode = XmltvSourceMode.URL)) },
                        )
                        RetroChoiceButton(
                            label = strings.modeXmltvFile,
                            selected = config.xmltvMode == XmltvSourceMode.FILE,
                            onClick = { onUpdateDraft(config.copy(xmltvMode = XmltvSourceMode.FILE)) },
                        )
                    }

                    Spacer(modifier = Modifier.height(9.dp))

                    when (config.xmltvMode) {
                        XmltvSourceMode.DUMMY -> {
                            Text(
                                text = strings.dummyXmltvDescription,
                                color = RetroColors.DirectvNavyDark,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        XmltvSourceMode.URL -> {
                            Text(
                                text = strings.xmltvUrlLabel,
                                color = RetroColors.TextBlack,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            RetroTextInput(
                                value = config.xmltvUrl,
                                onValueChange = { onUpdateDraft(config.copy(xmltvUrl = it)) },
                                placeholder = "https://example.com/epg.xml.gz",
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.urlUsernameLabel,
                                        color = RetroColors.TextDark,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    RetroTextInput(
                                        value = config.xmltvUsername,
                                        onValueChange = { onUpdateDraft(config.copy(xmltvUsername = it)) },
                                        placeholder = strings.urlUsernamePlaceholder,
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.urlPasswordLabel,
                                        color = RetroColors.TextDark,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    RetroTextInput(
                                        value = config.xmltvPassword,
                                        onValueChange = { onUpdateDraft(config.copy(xmltvPassword = it)) },
                                        placeholder = strings.urlPasswordPlaceholder,
                                        isPassword = true,
                                    )
                                }
                            }
                        }

                        XmltvSourceMode.FILE -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                RetroActionButton(
                                    label = strings.pickXmltvFileBtn,
                                    highlighted = false,
                                    onClick = onPickXmltvFile,
                                )
                                Text(
                                    text = config.xmltvFileName.ifBlank {
                                        config.xmltvFileUri.ifBlank { strings.noXmltvFileSelected }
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
                                text = strings.manualXmltvPathLabel,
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
                                isLoading -> statusMessage ?: strings.loadingPlaylistAndEpg
                                !errorMessage.isNullOrBlank() -> "${strings.errorPrefix}: $errorMessage"
                                else -> statusMessage.orEmpty()
                            },
                            color = RetroColors.TextWhite,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            // Bottom Action Bar:
            // [Save & Load] [Load Demo (Quick)] [Reload List] [Language: ...]   ...   [Back to TV]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(RetroColors.PanelGreyDark)
                    .directvRaisedBevel(thickness = 1.5.dp)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RetroActionButton(
                        label = if (isLoading) strings.loadingBtn else strings.saveAndLoadBtn,
                        highlighted = true,
                        enabled = !isLoading,
                        onClick = { onSaveAndLoad(config) },
                    )
                    RetroActionButton(
                        label = strings.loadDemoQuickBtn,
                        highlighted = false,
                        enabled = !isLoading,
                        onClick = onLoadDemo,
                    )
                    RetroActionButton(
                        label = strings.reloadListBtn,
                        highlighted = false,
                        enabled = !isLoading && canReload,
                        onClick = onReloadList,
                    )
                    RetroActionButton(
                        label = "${strings.languageBtnPrefix}: ${activeLanguage.nativeName}",
                        highlighted = false,
                        enabled = !isLoading,
                        onClick = onOpenLanguageSelector,
                    )
                }

                if (canDismiss) {
                    RetroActionButton(
                        label = strings.backToTvBtn,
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
internal fun RetroSettingsSection(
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
internal fun RetroChoiceButton(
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
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            text = if (selected) "● $label" else label,
            color = when {
                focused -> RetroColors.TextBlack
                selected -> RetroColors.FocusGoldBright
                else -> RetroColors.TextBlack
            },
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
internal fun RetroActionButton(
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
            .padding(horizontal = 13.dp, vertical = 9.dp),
    ) {
        Text(
            text = label,
            color = when {
                !enabled -> RetroColors.TextDark
                focused -> RetroColors.TextBlack
                highlighted -> RetroColors.TextWhite
                else -> RetroColors.TextBlack
            },
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
        )
    }
}

@Composable
internal fun RetroTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    isPassword: Boolean = false,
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
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                color = Color(0xFF6C7684),
                fontSize = 14.sp,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
            textStyle = TextStyle(
                color = RetroColors.TextBlack,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            cursorBrush = SolidColor(RetroColors.DirectvNavy),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused },
        )
    }
}
