package dev.mome.nativeapp.ui.screens

import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import dev.mome.nativeapp.ProviderExtension
import dev.mome.nativeapp.R

@Composable
internal fun MomeNavigationBar(
    selected: String,
    labels: Boolean,
    hideDownloads: Boolean,
    dynamicHomeScreen: Boolean = true,
    backdrop: GraphicsLayer? = null,
    origin: Offset = Offset.Zero,
    palette: SynopsisPalette? = null,
    onSelect: (String) -> Unit,
) {
    if (dynamicHomeScreen) {
        FloatingPillNavigationBar(
            selected = selected,
            labels = labels,
            hideDownloads = hideDownloads,
            backdrop = backdrop,
            origin = origin,
            palette = palette,
            onSelect = onSelect,
        )
    } else {
        ClassicNavigationBar(
            selected = selected,
            labels = labels,
            hideDownloads = hideDownloads,
            onSelect = onSelect,
        )
    }
}

@Composable
private fun FloatingPillNavigationBar(
    selected: String,
    labels: Boolean,
    hideDownloads: Boolean,
    backdrop: GraphicsLayer? = null,
    origin: Offset = Offset.Zero,
    palette: SynopsisPalette? = null,
    onSelect: (String) -> Unit,
) {
    val lightMode = isMomeLightMode
    val wash = palette?.wash ?: if (lightMode) Color(0xFFFFFFFF) else Color(0xFF141416)
    val accent = palette?.accent ?: MomeOnSurface
    val navTint = MomeOnSurface

    // Morph background wash adapting dynamically to screen background
    val pillBg = remember(wash, backdrop, lightMode) {
        wash.copy(alpha = if (backdrop != null) (if (lightMode) 0.78f else 0.52f) else (if (lightMode) 0.94f else 0.86f))
    }

    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 410.dp)
                .fillMaxWidth()
                .height(64.dp)
                .shadow(
                    elevation = 18.dp,
                    shape = CircleShape,
                    ambientColor = wash.copy(alpha = 0.70f),
                    spotColor = Color.Black.copy(alpha = 0.85f),
                )
                .clip(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            // Real-time backdrop blur + refraction lens sample if available
            if (backdrop != null) {
                BackdropSample(backdrop, origin, Modifier.matchParentSize(), lens = true)
            }

            // Morph blur tint and specular highlights matching background palette
            Box(
                Modifier
                    .matchParentSize()
                    .background(pillBg)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                accent.copy(alpha = if (lightMode) 0.10f else 0.20f),
                                wash.copy(alpha = 0.10f),
                                (if (lightMode) Color.Black.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.35f)),
                            )
                        )
                    )
            )

            // Dynamic glassy rim border matching background palette
            Box(
                Modifier
                    .matchParentSize()
                    .border(
                        0.5.dp,
                        Brush.verticalGradient(
                            listOf(
                                accent.copy(alpha = 0.45f),
                                wash.copy(alpha = 0.20f),
                                accent.copy(alpha = 0.30f),
                            )
                        ),
                        CircleShape,
                    )
            )

            Row(
                Modifier
                    .fillMaxSize()
                    .selectableGroup()
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val destinations = listOf("Home", "Downloads", "Watchlist", "Settings")
                    .filterNot { hideDownloads && it == "Downloads" }

                destinations.forEach { destination ->
                    val active = selected == destination
                    val interactionSource = remember(destination) { MutableInteractionSource() }

                    val activeCapsuleBg = remember(active, accent, wash) {
                        if (active) {
                            Brush.horizontalGradient(
                                listOf(
                                    accent.copy(alpha = 0.22f),
                                    wash.copy(alpha = 0.15f),
                                    accent.copy(alpha = 0.22f),
                                )
                            )
                        } else null
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .padding(horizontal = 3.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .then(
                                if (active && activeCapsuleBg != null) {
                                    Modifier
                                        .background(activeCapsuleBg)
                                        .border(0.5.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                                } else Modifier
                            )
                            .pressFeedback(interactionSource)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = ripple(bounded = true, radius = 28.dp),
                                role = Role.Tab,
                                onClick = { onSelect(destination) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            when (destination) {
                                "Home" -> Icon(
                                    painter = painterResource(R.drawable.ic_home),
                                    contentDescription = "Home",
                                    modifier = Modifier.size(23.dp),
                                    tint = if (active) navTint else navTint.copy(alpha = 0.62f),
                                )
                                "Downloads" -> Icon(
                                    painter = painterResource(R.drawable.ic_download),
                                    contentDescription = "Downloads",
                                    modifier = Modifier.size(23.dp),
                                    tint = if (active) navTint else navTint.copy(alpha = 0.62f),
                                )
                                "Watchlist" -> Icon(
                                    painter = painterResource(if (active) R.drawable.watch_bookmark_filled else R.drawable.watch_bookmark),
                                    contentDescription = "Watchlist",
                                    modifier = Modifier.size(23.dp),
                                    tint = if (active) navTint else navTint.copy(alpha = 0.62f),
                                )
                                else -> Icon(
                                    painter = painterResource(R.drawable.ic_settings_nav),
                                    contentDescription = "Settings",
                                    modifier = Modifier.size(23.dp),
                                    tint = if (active) navTint else navTint.copy(alpha = 0.62f),
                                )
                            }
                            if (labels) {
                                Text(
                                    text = destination,
                                    modifier = Modifier.padding(top = 2.dp),
                                    color = if (active) navTint else navTint.copy(alpha = 0.62f),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClassicNavigationBar(
    selected: String,
    labels: Boolean,
    hideDownloads: Boolean,
    onSelect: (String) -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface, contentColor = MomeOnSurface) {
        Row(
            Modifier.fillMaxWidth().selectableGroup().navigationBarsPadding().height(if (labels) 66.dp else 54.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf("Home", "Downloads", "Watchlist", "Settings").filterNot { hideDownloads && it == "Downloads" }.forEach { destination ->
                val active = selected == destination
                val glyph = when (destination) {
                    "Home" -> "home"
                    "Downloads" -> "download"
                    "Watchlist" -> "bookmark"
                    else -> "settings"
                }
                val interactionSource = remember(destination) { MutableInteractionSource() }
                Column(
                    Modifier.weight(1f).fillMaxHeight().semantics { if (!labels) contentDescription = destination }
                        .pressFeedback(interactionSource)
                        .selectable(selected = active, interactionSource = interactionSource, indication = null,
                            role = Role.Tab) { onSelect(destination) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(Modifier.size(52.dp, 30.dp).background(if (active) MomeRaised else Color.Transparent,
                        CircleShape), contentAlignment = Alignment.Center) {
                        MomeIcon(glyph, size = 22.dp, color = if (active) MomeOnSurface else MomeMuted)
                    }
                    if (labels) {
                        Text(
                            destination,
                            Modifier.padding(top = 3.dp),
                            color = if (active) MomeOnSurface else MomeMuted,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ProviderDrawerPanel(
    visible: Boolean,
    providers: List<ProviderExtension>,
    selectedProvider: String,
    dynamicHomeScreen: Boolean = true,
    amoled: Boolean = false,
    lightMode: Boolean = isMomeLightMode,
    backdrop: GraphicsLayer? = null,
    origin: Offset = Offset.Zero,
    palette: SynopsisPalette? = null,
    onClose: () -> Unit,
    onSelectProvider: (ProviderExtension) -> Unit,
    onToggleTheme: () -> Unit = {},
    onOpenCast: () -> Unit = {},
    onSelectDownloads: () -> Unit,
    onSelectSettings: () -> Unit,
    onManageProviders: () -> Unit,
) {
    val wash = palette?.wash ?: if (lightMode) Color(0xFFFFFFFF) else Color(0xFF141416)
    val accent = palette?.accent ?: MomeOnSurface
    val sheetShape = RoundedCornerShape(topEnd = 22.dp, bottomEnd = 22.dp)
    val sheetBg = when {
        dynamicHomeScreen -> wash.copy(alpha = if (backdrop != null) (if (lightMode) 0.84f else 0.56f) else (if (lightMode) 0.96f else 0.88f))
        lightMode -> Color(0xFFFFFFFF)
        amoled -> Color.Black
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(durationMillis = 280, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(durationMillis = 230, easing = FastOutSlowInEasing)),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0x88000000))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClose,
                ),
        ) {
            Box(
                modifier = Modifier
                    .animateEnterExit(
                        enter = slideInHorizontally(
                            animationSpec = tween(durationMillis = 340, easing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)),
                            initialOffsetX = { -it },
                        ),
                        exit = slideOutHorizontally(
                            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                            targetOffsetX = { -it },
                        ),
                    )
                    .width(310.dp)
                    .fillMaxHeight()
                    .shadow(
                        elevation = 24.dp,
                        shape = sheetShape,
                        ambientColor = if (dynamicHomeScreen) wash.copy(alpha = 0.70f) else Color.Black.copy(alpha = 0.85f),
                        spotColor = Color.Black.copy(alpha = 0.90f),
                    )
                    .clip(sheetShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                if (dynamicHomeScreen && backdrop != null) {
                    BackdropSample(backdrop, origin, Modifier.matchParentSize(), lens = false)
                }
                Box(
                    Modifier
                        .matchParentSize()
                        .background(sheetBg)
                        .then(
                            if (dynamicHomeScreen) {
                                Modifier.background(
                                    Brush.verticalGradient(
                                        listOf(
                                            accent.copy(alpha = if (lightMode) 0.08f else 0.16f),
                                            wash.copy(alpha = 0.08f),
                                            if (lightMode) Color.Black.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.34f),
                                        )
                                    )
                                )
                            } else Modifier
                        )
                        .border(
                            width = 0.6.dp,
                            brush = if (dynamicHomeScreen) {
                                Brush.verticalGradient(
                                    listOf(
                                        accent.copy(alpha = 0.42f),
                                        wash.copy(alpha = 0.18f),
                                        accent.copy(alpha = 0.28f),
                                    )
                                )
                            } else {
                                SolidColor(if (amoled) Color.White.copy(alpha = 0.12f) else MomeEdge)
                            },
                            shape = sheetShape,
                        )
                )

                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    Column(Modifier.padding(start = 22.dp, end = 16.dp, top = 20.dp, bottom = 14.dp)) {
                        KrizFlixWordmark(
                            onDarkOverlay = false,
                            fontSize = 24.sp,
                            showEmblem = true,
                            modifier = Modifier.padding(bottom = 10.dp),
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Choose source",
                                modifier = Modifier.weight(1f),
                                color = MomeOnSurface,
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(MomeRaised)
                                    .border(0.5.dp, MomeEdge, CircleShape)
                                    .pressAction(onClick = onToggleTheme),
                                contentAlignment = Alignment.Center,
                            ) {
                                MomeIcon(
                                    name = if (lightMode) "moon" else "sun",
                                    size = 19.dp,
                                    color = MomeOnSurface,
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MomeEdge)
                    androidx.compose.foundation.lazy.LazyColumn(
                        Modifier.springEdge().weight(1f).padding(horizontal = 8.dp),
                    ) {
                        items(providers.size, key = { providers[it].value }) { index ->
                            val provider = providers[index]
                            val chosen = provider.value == selectedProvider
                            val chosenModifier = if (chosen) {
                                if (dynamicHomeScreen) {
                                    Modifier
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(
                                                    accent.copy(alpha = 0.22f),
                                                    wash.copy(alpha = 0.15f),
                                                    accent.copy(alpha = 0.22f),
                                                )
                                            )
                                        )
                                        .border(0.5.dp, accent.copy(alpha = 0.35f), MomeCardShape)
                                } else {
                                    Modifier.background(MomeOnSurface.copy(alpha = if (amoled) .10f else .08f))
                                }
                            } else Modifier

                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 3.dp)
                                    .clip(MomeCardShape)
                                    .then(chosenModifier)
                                    .pressAction { onSelectProvider(provider) }
                                    .padding(horizontal = 14.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (provider.value.equals("krizflix", true) || provider.value.equals("mome", true) || provider.value.equals("airflix", true)) {
                                    Image(
                                        painter = painterResource(R.drawable.krizflix_app_icon_1796758727347),
                                        contentDescription = "KrizFlix",
                                        modifier = Modifier.size(25.dp).clip(RoundedCornerShape(6.dp)),
                                        contentScale = ContentScale.Crop,
                                    )
                                } else if (provider.icon.isNotBlank()) {
                                    AsyncImage(provider.icon, provider.displayName, Modifier.size(25.dp).clip(RoundedCornerShape(6.dp)))
                                } else {
                                    MomeIcon("play", Modifier.size(24.dp), size = 21.dp, color = if (chosen) MomeOnSurface else MomeMuted)
                                }
                                Text(
                                    provider.displayName,
                                    Modifier.weight(1f).padding(start = 12.dp),
                                    color = if (chosen) MomeOnSurface else MomeOnSurface.copy(alpha = 0.82f),
                                    fontSize = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (chosen) MomeIcon("check", size = 18.dp, color = MomeOnSurface)
                            }
                        }
                        if (providers.isEmpty()) {
                            item {
                                Text(
                                    "No providers installed",
                                    Modifier.padding(20.dp),
                                    color = MomeMuted,
                                )
                            }
                        }
                        item(key = "add-new-source") {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(MomeCardShape)
                                    .border(0.6.dp, MomeEdge, MomeCardShape)
                                    .pressAction(onClick = onManageProviders)
                                    .padding(horizontal = 14.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(25.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MomeRaised),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.provider_add),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MomeOnSurface,
                                    )
                                }
                                Text(
                                    "+ Add new source",
                                    Modifier.weight(1f).padding(start = 12.dp),
                                    color = MomeOnSurface,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MomeEdge)
                    DrawerAction(
                        title = if (lightMode) "Switch to Dark Mode" else "Switch to Light Mode",
                        icon = if (lightMode) "moon" else "sun",
                        onClick = onToggleTheme,
                    )
                    DrawerAction("Cast to Device", "cast", onOpenCast)
                    DrawerAction("Downloads", "download", onSelectDownloads)
                    DrawerAction("Provider Manager", "play", onManageProviders)
                    DrawerAction("Settings", "settings", onSelectSettings)
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun DrawerAction(title: String, icon: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(MomeCardShape).pressAction(onClick = onClick).padding(horizontal = 21.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MomeIcon(icon, size = 22.dp, color = MomeMuted)
        Text(title, Modifier.padding(start = 17.dp), color = MomeOnSurface, fontSize = 16.sp)
    }
}

@Composable
internal fun HomeGlassAction(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    active: Boolean = false,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                if (active) Color(0xFF0A84FF).copy(alpha = 0.45f)
                else Color.Black.copy(alpha = 0.35f),
                CircleShape,
            )
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.18f),
                        Color.White.copy(alpha = 0.06f),
                        Color.Black.copy(alpha = 0.18f),
                    )
                ),
                CircleShape,
            )
            .border(
                0.5.dp,
                Brush.linearGradient(
                    listOf(
                        if (active) Color(0xFF70B8FF) else Color.White.copy(alpha = 0.45f),
                        Color.White.copy(alpha = 0.12f),
                        if (active) Color(0xFF409CFF) else Color.White.copy(alpha = 0.32f),
                    )
                ),
                CircleShape,
            )
            .pressFeedback(source)
            .clickable(
                interactionSource = source,
                indication = ripple(bounded = false, radius = size / 2),
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = label,
            modifier = Modifier.size(iconSize),
            tint = if (active) Color(0xFF82C4FF) else Color.White,
        )
    }
}

@Composable
internal fun HomeActions(
    openMenu: () -> Unit,
    openSearch: () -> Unit,
    openCast: (() -> Unit)? = null,
    isCasting: Boolean = false,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        HomeGlassAction(
            icon = R.drawable.menu_lines,
            label = "Open menu",
            onClick = openMenu,
            modifier = Modifier.align(Alignment.CenterStart),
            size = 44.dp,
            iconSize = 22.dp,
        )
        KrizFlixWordmark(
            onDarkOverlay = true,
            fontSize = 22.sp,
            showEmblem = true,
            modifier = Modifier.align(Alignment.Center),
        )
        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (openCast != null) {
                HomeGlassAction(
                    icon = R.drawable.ic_cast,
                    label = if (isCasting) "Cast Controller (Connected)" else "Cast to device",
                    onClick = openCast,
                    size = 44.dp,
                    iconSize = 20.dp,
                    active = isCasting,
                )
            }
            HomeGlassAction(R.drawable.provider_search, "Search titles", openSearch, size = 44.dp, iconSize = 22.dp)
        }
    }
}

@Composable
internal fun KrizFlixWordmark(
    onDarkOverlay: Boolean,
    fontSize: TextUnit = 22.sp,
    showEmblem: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val primaryInk = if (onDarkOverlay) Color.White else MomeOnSurface
    val accentCrimson = Color(0xFFE50914)
    val wordmarkShadow = if (onDarkOverlay) {
        Shadow(color = Color.Black.copy(alpha = 0.65f), offset = Offset(0f, 2f), blurRadius = 8f)
    } else null
    Row(
        modifier = modifier.semantics { contentDescription = "KrizFlix" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        if (showEmblem) {
            Image(
                painter = painterResource(R.drawable.krizflix_app_icon_1796758727347),
                contentDescription = null,
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .border(0.6.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(7.dp)),
                contentScale = ContentScale.Crop,
            )
        }
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = primaryInk, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)) {
                    append("KRIZ")
                }
                withStyle(SpanStyle(color = accentCrimson, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)) {
                    append("FLIX")
                }
            },
            style = TextStyle(
                fontSize = fontSize,
                shadow = wordmarkShadow,
            ),
            maxLines = 1,
        )
    }
}

@Composable
internal fun ProviderHero(
    image: String,
    title: String,
    genres: List<String>,
    logo: String?,
    imdbId: String?,
    palette: SynopsisPalette? = null,
    dynamicBg: Boolean = false,
    onSelect: () -> Unit,
) {
    var loadingArtwork by remember(image) { mutableStateOf(image.isNotBlank()) }
    val heroBg = if (dynamicBg && palette != null) palette.wash else MomeSurface
    val heroShape = if (dynamicBg) RectangleShape else HomeHeroShape
    Box(Modifier.fillMaxWidth().height(HomeHeroHeight).clip(heroShape).background(heroBg)) {
        if (loadingArtwork) HomeArtworkSkeleton(Modifier.matchParentSize())
        AsyncImage(
            model = image,
            contentDescription = null,
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Crop,
            onSuccess = { loadingArtwork = false },
            onError = { loadingArtwork = false },
        )
        val context = LocalContext.current
        if (dynamicBg && palette != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && image.isNotBlank()) {
            val blurModel = remember(context, image) {
                ImageRequest.Builder(context)
                    .data(image)
                    .size(180, 240)
                    .allowHardware(true)
                    .build()
            }
            Box(
                Modifier.matchParentSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
                    val mask = Brush.verticalGradient(.55f to Color.Transparent, .85f to Color.Black)
                    onDrawWithContent {
                        drawContent()
                        drawRect(mask, blendMode = BlendMode.DstIn)
                    }
                },
            ) {
                AsyncImage(
                    model = blurModel,
                    contentDescription = null,
                    modifier = Modifier.matchParentSize().blur(14.dp, BlurredEdgeTreatment.Rectangle),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        val scrim = remember(dynamicBg, palette?.wash) {
            if (dynamicBg && palette != null) {
                Brush.verticalGradient(
                    .0f to Color.Black.copy(alpha = .22f),
                    .28f to Color.Black.copy(alpha = .08f),
                    .45f to Color.Transparent,
                    .65f to palette.wash.copy(.30f),
                    .82f to palette.wash.copy(.72f),
                    .94f to palette.wash.copy(.95f),
                    1f to palette.wash,
                )
            } else {
                HomeHeroScrim
            }
        }
        Box(Modifier.matchParentSize().background(scrim))
        Column(
            Modifier.align(Alignment.BottomCenter).padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SynopsisTitle(title, logo, imdbId, centered = true)
            if (genres.isNotEmpty()) Text(
                genres.take(3).joinToString("  ·  "),
                Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val btnContainer = if (dynamicBg && palette != null) palette.accent else MaterialTheme.colorScheme.primary
            val isLight = btnContainer.luminance() > 0.5f
            val btnContent = if (isLight) Color.Black else Color.White
            Button(
                onClick = onSelect,
                modifier = Modifier.padding(top = 14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = btnContainer,
                    contentColor = btnContent,
                ),
            ) {
                Icon(painterResource(R.drawable.flow_play), null, Modifier.size(16.dp), tint = btnContent)
                Spacer(Modifier.width(8.dp))
                Text("Watch now", color = btnContent)
            }
        }
    }
}

internal val HomeHeroShape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
internal val HomeHeroHeight = 410.dp
internal val HomeHeroScrim = Brush.verticalGradient(
    0f to Color.Black.copy(.2f), .28f to Color.Black.copy(.08f),
    .7f to Color.Black.copy(.72f), 1f to MomeBlack,
)
