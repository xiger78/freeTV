package com.xiger78.freetv

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.NavigateBefore
import androidx.compose.material.icons.filled.NavigateNext
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SportsBaseball
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.launch

private val BrandBlue = Color(0xFF1769E0)
private val AppBackground = Color(0xFFF7F9FC)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                FreeTvApp()
            }
        }
    }
}

private enum class MainTab(val label: String) { TV("TV"), RADIO("라디오"), SETTINGS("설정") }

private sealed class Page {
    object Home : Page()
    data class CountryChannels(val kind: MediaKind, val country: Country) : Page()
    data class Player(val channels: List<Channel>, val index: Int) : Page()
    data class MediaSettings(val kind: MediaKind) : Page()
    object SourceSettings : Page()
    data class Sports(val baseball: Boolean) : Page()
}

@Composable
private fun FreeTvApp() {
    var tab by remember { mutableStateOf(MainTab.TV) }
    var page: Page by remember { mutableStateOf(Page.Home) }

    fun navigate(next: Page) {
        page = next
    }

    Scaffold(
        containerColor = AppBackground,
        bottomBar = {
            if (page is Page.Home) {
                NavigationBar {
                    MainTab.values().forEach { item ->
                        NavigationBarItem(
                            selected = tab == item,
                            onClick = { tab = item },
                            icon = {
                                Icon(
                                    when (item) {
                                        MainTab.TV -> Icons.Default.Tv
                                        MainTab.RADIO -> Icons.Default.Radio
                                        MainTab.SETTINGS -> Icons.Default.Settings
                                    },
                                    contentDescription = item.label
                                )
                            },
                            label = { Text(item.label) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (val current = page) {
                Page.Home -> when (tab) {
                    MainTab.TV -> MediaMenu(MediaKind.TV, navigate = ::navigate)
                    MainTab.RADIO -> MediaMenu(MediaKind.RADIO, navigate = ::navigate)
                    MainTab.SETTINGS -> SettingsMenu(navigate = ::navigate)
                }
                is Page.CountryChannels -> ChannelListScreen(
                    kind = current.kind,
                    country = current.country,
                    onBack = { page = Page.Home },
                    onPlay = { channels, index -> page = Page.Player(channels, index) }
                )
                is Page.Player -> PlayerScreen(
                    channels = current.channels,
                    initialIndex = current.index,
                    onBack = { page = Page.Home }
                )
                is Page.MediaSettings -> MediaSettingsScreen(current.kind) { page = Page.Home }
                Page.SourceSettings -> SourceSettingsScreen { page = Page.Home }
                is Page.Sports -> SportsScreen(current.baseball) { page = Page.Home }
            }
        }
    }
}

@Composable
private fun ScreenHeader(title: String, onBack: (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "뒤로")
            }
        }
        Text(title, style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
private fun MediaMenu(kind: MediaKind, navigate: (Page) -> Unit) {
    val context = LocalContext.current
    val preferences = remember { AppPreferences(context) }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(if (kind == MediaKind.TV) "freeTV" else "freeRadio")
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                MenuCard("공지사항", "공개 스트림만 제공하며 채널 상태는 수시로 바뀔 수 있습니다.") {}
            }
            items(supportedCountries.filter { preferences.isCountryVisible(kind, it.code) }) { country ->
                MenuCard(
                    "${country.flag} ${country.label}",
                    if (kind == MediaKind.TV) "실시간 TV 채널" else "인터넷 라디오"
                ) { navigate(Page.CountryChannels(kind, country)) }
            }
            item {
                MenuCard("⚽ 스포츠중계 [한국축구]", "최근 30일 및 예정 경기") {
                    navigate(Page.Sports(baseball = false))
                }
            }
            item {
                MenuCard("⚾ 스포츠중계 [한국야구]", "최근 30일 및 예정 경기") {
                    navigate(Page.Sports(baseball = true))
                }
            }
        }
    }
}

@Composable
private fun MenuCard(title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(subtitle, color = Color.Gray, fontSize = 13.sp)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color.Gray)
        }
    }
}

@Composable
private fun SettingsMenu(navigate: (Page) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("설정")
        LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { MenuCard("M3U 파일 자동 갱신", "매일 오전 6시 · 갱신 주소 관리") { navigate(Page.SourceSettings) } }
            item { MenuCard("TV 설정", "나라, 자막, 표시 채널 관리") { navigate(Page.MediaSettings(MediaKind.TV)) } }
            item { MenuCard("라디오 설정", "나라, 자막, 표시 채널 관리") { navigate(Page.MediaSettings(MediaKind.RADIO)) } }
            item { MenuCard("축구", "한국 축구 일정") { navigate(Page.Sports(false)) } }
            item { MenuCard("야구", "한국 야구 일정") { navigate(Page.Sports(true)) } }
        }
    }
}

@Composable
private fun ChannelListScreen(
    kind: MediaKind,
    country: Country,
    onBack: () -> Unit,
    onPlay: (List<Channel>, Int) -> Unit
) {
    val context = LocalContext.current
    val repository = remember { ChannelRepository(context) }
    val preferences = remember { AppPreferences(context) }
    var channels by remember { mutableStateOf<List<Channel>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(kind, country.code) {
        loading = true
        error = null
        runCatching {
            if (kind == MediaKind.TV) repository.tvChannels(country.code)
            else repository.radioChannels(country.code)
        }.onSuccess {
            channels = it.filter(preferences::isChannelVisible)
        }.onFailure {
            error = it.message ?: "채널을 불러오지 못했습니다."
        }
        loading = false
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("${country.flag} ${country.label} ${if (kind == MediaKind.TV) "TV" else "라디오"}", onBack)
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = BrandBlue)
            }
            error != null -> EmptyMessage(error!!)
            channels.isEmpty() -> EmptyMessage("현재 표시 가능한 채널이 없습니다.")
            else -> LazyColumn(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(channels) { channel ->
                    val index = channels.indexOf(channel)
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onPlay(channels, index) },
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (channel.available) Icons.Default.CheckCircle else Icons.Default.Error,
                                contentDescription = null,
                                tint = if (channel.available) Color(0xFF27A465) else Color.Gray
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(channel.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    channel.quality ?: if (channel.available) "재생 가능" else "상태 미확인",
                                    color = Color.Gray,
                                    fontSize = 12.sp
                                )
                            }
                            Icon(Icons.Default.PlayArrow, contentDescription = "재생", tint = BrandBlue)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyMessage(message: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(message, color = Color.Gray)
    }
}

@Composable
private fun PlayerScreen(channels: List<Channel>, initialIndex: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    var index by remember { mutableStateOf(initialIndex.coerceIn(channels.indices)) }
    val channel = channels[index]
    val player = remember {
        ExoPlayer.Builder(context).build().apply { playWhenReady = true }
    }

    LaunchedEffect(channel.url) {
        player.setMediaItem(MediaItem.fromUri(channel.url))
        player.prepare()
        player.play()
    }
    DisposableEffect(Unit) {
        onDispose { player.release() }
    }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(
            Modifier.fillMaxWidth().background(Color(0xFF111111)).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "뒤로", tint = Color.White)
            }
            Text(channel.name, color = Color.White, modifier = Modifier.weight(1f))
        }
        AndroidView(
            factory = { PlayerView(it).apply { this.player = player } },
            modifier = Modifier.fillMaxWidth().weight(1f),
            update = { it.player = player }
        )
        if (channel.countryCode != "KR") {
            Text(
                "자막: 방송 자체 자막 트랙이 제공되는 경우 플레이어에서 선택할 수 있습니다.",
                color = Color.White,
                modifier = Modifier.fillMaxWidth().background(Color(0xFF202020)).padding(12.dp),
                fontSize = 13.sp
            )
        }
        Row(
            Modifier.fillMaxWidth().background(Color(0xFF111111)).padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            PlayerAction(Icons.Default.NavigateBefore, "이전") {
                if (index > 0) index--
            }
            PlayerAction(Icons.Default.PlayArrow, "현재") {
                player.seekToDefaultPosition()
                player.play()
            }
            PlayerAction(Icons.Default.NavigateNext, "다음") {
                if (index < channels.lastIndex) index++
            }
            PlayerAction(Icons.Default.Save, "저장") {
                shareChannel(context, channel, "freeTV 채널 저장")
            }
            PlayerAction(Icons.Default.Share, "공유") {
                shareChannel(context, channel, "freeTV 실시간 방송 공유")
            }
        }
    }
}

@Composable
private fun PlayerAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, action: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = action) {
            Icon(icon, contentDescription = label, tint = Color.White)
        }
        Text(label, color = Color.White, fontSize = 11.sp)
    }
}

private fun shareChannel(context: android.content.Context, channel: Channel, title: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, channel.name)
        putExtra(Intent.EXTRA_TEXT, "${channel.name}\n${channel.url}")
    }
    context.startActivity(Intent.createChooser(intent, title))
}

@Composable
private fun SourceSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val preferences = remember { AppPreferences(context) }
    val repository = remember { ChannelRepository(context) }
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf(preferences.sourceUrl) }
    var status by remember { mutableStateOf("매일 오전 6시에 자동 갱신됩니다.") }
    var refreshing by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("M3U 파일 자동 갱신", onBack)
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("GitHub / 인터넷 갱신 주소", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = source,
                onValueChange = { source = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("JSON 또는 M3U 주소") },
                supportingText = { Text("기본값: iptv-org 공개 스트림 API") }
            )
            Button(
                onClick = {
                    preferences.sourceUrl = source.trim()
                    refreshing = true
                    scope.launch {
                        status = runCatching { repository.refreshTv() }
                            .fold(
                                onSuccess = { "${it}개 스트림 정보를 갱신했습니다." },
                                onFailure = { "갱신 실패: ${it.message}" }
                            )
                        refreshing = false
                    }
                },
                enabled = source.startsWith("http") && !refreshing
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (refreshing) "갱신 중" else "저장하고 지금 갱신")
            }
            Text(status, color = Color.Gray)
            Text(
                "저작권자가 공개한 스트림만 등록하세요. 이 앱은 유료·차단 콘텐츠의 우회를 지원하지 않습니다.",
                color = Color(0xFF8A5A00),
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun MediaSettingsScreen(kind: MediaKind, onBack: () -> Unit) {
    val context = LocalContext.current
    val preferences = remember { AppPreferences(context) }
    var version by remember { mutableStateOf(0) }
    var selectedCountry by remember { mutableStateOf<Country?>(null) }

    if (selectedCountry != null) {
        ChannelVisibilityScreen(kind, selectedCountry!!, onBack = { selectedCountry = null })
        return
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(if (kind == MediaKind.TV) "TV 설정" else "라디오 설정", onBack)
        LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp)) {
            item {
                SettingSwitch(
                    title = "번역 자막 표시",
                    description = "방송에 자막 트랙이 있는 경우 표시",
                    checked = preferences.subtitlesEnabled,
                    onChanged = {
                        preferences.subtitlesEnabled = it
                        version++
                    }
                )
                Divider(Modifier.padding(vertical = 12.dp))
                Text("나라별 메뉴 표시", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
            }
            items(supportedCountries) { country ->
                val visible = preferences.isCountryVisible(kind, country.code)
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { selectedCountry = country }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${country.flag} ${country.label}", modifier = Modifier.weight(1f))
                    Switch(
                        checked = visible,
                        onCheckedChange = {
                            preferences.setCountryVisible(kind, country.code, it)
                            version++
                        }
                    )
                    Icon(Icons.Default.ChevronRight, contentDescription = "채널 선택")
                }
            }
        }
    }
}

@Composable
private fun SettingSwitch(title: String, description: String, checked: Boolean, onChanged: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, color = Color.Gray, fontSize = 13.sp)
        }
        Switch(checked = checked, onCheckedChange = onChanged)
    }
}

@Composable
private fun ChannelVisibilityScreen(kind: MediaKind, country: Country, onBack: () -> Unit) {
    val context = LocalContext.current
    val repository = remember { ChannelRepository(context) }
    val preferences = remember { AppPreferences(context) }
    var channels by remember { mutableStateOf<List<Channel>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var version by remember { mutableStateOf(0) }

    LaunchedEffect(country.code, kind) {
        channels = runCatching {
            if (kind == MediaKind.TV) repository.tvChannels(country.code)
            else repository.radioChannels(country.code)
        }.getOrDefault(emptyList())
        loading = false
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("${country.label} 채널 표시", onBack)
        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            Text(
                "기본값은 재생 가능한 모든 채널 표시입니다.",
                modifier = Modifier.padding(horizontal = 20.dp),
                color = Color.Gray
            )
            LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp)) {
                items(channels) { channel ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(channel.name, modifier = Modifier.weight(1f))
                        Switch(
                            checked = preferences.isChannelVisible(channel),
                            onCheckedChange = {
                                preferences.setChannelVisible(channel, it)
                                version++
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SportsScreen(baseball: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val repository = remember { ChannelRepository(context) }
    var events by remember { mutableStateOf<List<SportsEvent>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(baseball) {
        runCatching { repository.sportsEvents(baseball) }
            .onSuccess { events = it }
            .onFailure { error = it.message }
        loading = false
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(if (baseball) "한국 야구 일정" else "한국 축구 일정", onBack)
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            error != null -> EmptyMessage("일정을 불러오지 못했습니다: $error")
            events.isEmpty() -> EmptyMessage("최근 및 예정 경기 정보가 없습니다.")
            else -> LazyColumn(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(events) { event ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (baseball) Icons.Default.SportsBaseball else Icons.Default.SportsSoccer,
                                contentDescription = null,
                                tint = BrandBlue
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(event.title, style = MaterialTheme.typography.titleMedium)
                                Text("${event.date} · ${event.status}", color = Color.Gray, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
