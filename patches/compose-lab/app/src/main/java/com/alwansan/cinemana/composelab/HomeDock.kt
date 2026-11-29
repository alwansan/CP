package com.alwansan.cinemana.composelab

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Stable logical order from the verified original Material dock. The host,
// not this composable, owns selected route, legacy dispatch and back stack.
// The Downloads entry is an existing dynamic action, not a fabricated ID.
internal enum class HomeDockRoute(val key: String, val label: String, val legacyResource: String?) {
    HOME("home","الرئيسية","navigation_home"),
    CATEGORIES("categories","الأقسام","navigation_categories"),
    SEARCH("search","بحث","navigation_search"),
    DOWNLOADS("downloads","التنزيلات",null),
    ACCOUNT("account","الحساب","navigation_profile")
}

// No owner client, IO, polling, remembered route, or background worker.
// Respect the host layout direction. The account icon is a local fallback,
// not an authenticated avatar; the host may supply its own image content.
@Composable
internal fun HomeDock(
    selected: HomeDockRoute,
    onRequest: (HomeDockRoute) -> Unit,
    modifier: Modifier = Modifier,
    motion: Boolean = true,
    accountIcon: (@Composable () -> Unit)? = null
) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Color(0xff191b20)).padding(4.dp).selectableGroup(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HomeDockRoute.values().forEachIndexed { index, route ->
            val active = route == selected
            val fraction by animateFloatAsState(
                targetValue = if (active) 1f else 0f,
                animationSpec = if (motion) tween(180) else snap(),
                label = "homeDockSelection"
            )
            val color = if (active) Color(0xfff8f4ee) else Color(0xffb7b6bb)
            Column(
                Modifier.weight(1f).heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xff42464f).copy(alpha = fraction))
                    .selectable(selected = active, role = Role.Tab, onClick = { onRequest(route) })
                    .testTag("route-$index")
                    // Android's accessibility delegate creates separate fake name/role
                    // children for merging non-leaf nodes; Compose test trees omit them.
                    // Clear descendants at the tab itself, AFTER selectable and testTag:
                    // keep the real action, Role.Tab and controlled selection, and make
                    // the accessible tab a leaf with its own name. No synthetic click.
                    .clearAndSetSemantics { contentDescription = route.label }
                    .padding(horizontal = 2.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                    if (route == HomeDockRoute.ACCOUNT && accountIcon != null) accountIcon()
                    else DockGlyph(route,color)
                }
                Spacer(Modifier.height(3.dp))
                // Still draw the label; the named tab owns its accessibility
                // semantics. Avoid duplicate announcements of this label.
                Text(route.label,color=color,fontSize=11.sp,textAlign=TextAlign.Center,maxLines=2)
            }
        }
    }
}

// Original geometric symbols, not copied artwork; label provides the tab's
// accessibility name. No external icon dependency or raster asset.
@Composable
private fun DockGlyph(route: HomeDockRoute, color: Color) {
    Canvas(Modifier.fillMaxSize()) {
        val s = size.minDimension / 24f
        val w = 1.9f * s
        fun p(x: Float,y: Float)=Offset(x*s,y*s)
        fun line(x: Float,y: Float,u: Float,v: Float) =
            drawLine(color,p(x,y),p(u,v),w,StrokeCap.Round)
        when(route) {
            HomeDockRoute.HOME -> {
                val roof = Path().apply {
                    moveTo(3f*s,11f*s);lineTo(12f*s,3f*s);lineTo(21f*s,11f*s)
                    lineTo(19f*s,11f*s);lineTo(19f*s,21f*s);lineTo(14.5f*s,21f*s)
                    lineTo(14.5f*s,14f*s);lineTo(9.5f*s,14f*s);lineTo(9.5f*s,21f*s)
                    lineTo(5f*s,21f*s);lineTo(5f*s,11f*s);close()
                }
                drawPath(roof,color)
            }
            HomeDockRoute.CATEGORIES -> {
                for (x in listOf(4f,13f)) for (y in listOf(4f,13f))
                    drawRoundRect(color,p(x,y),Size(7f*s,7f*s),CornerRadius(1.5f*s),style=Stroke(w))
            }
            HomeDockRoute.SEARCH -> {
                drawCircle(color,6.5f*s,p(10.5f,10.5f),style=Stroke(w))
                line(15.5f,15.5f,21f,21f)
            }
            HomeDockRoute.DOWNLOADS -> {
                line(12f,3f,12f,16f);line(6.5f,11f,12f,16.5f);line(17.5f,11f,12f,16.5f)
                line(5f,20.5f,19f,20.5f)
            }
            HomeDockRoute.ACCOUNT -> {
                drawCircle(color,9f*s,p(12f,12f),style=Stroke(w))
                drawCircle(color,3f*s,p(12f,9f))
                drawRoundRect(color,p(7f,13f),Size(10f*s,4.5f*s),CornerRadius(2.25f*s))
            }
        }
    }
}
