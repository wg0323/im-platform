package com.im.platform.demo.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.im.platform.demo.R
import com.im.platform.demo.ui.theme.OnlineGreen

/**
 * 头像兜底素材：有真实头像 URL 时优先加载网络头像，加载失败或为空时回退本地素材。
 */
object AvatarCatalog {

    val self: Int = R.drawable.avatar_self

    private val people = listOf(
        R.drawable.avatar_alex,
        R.drawable.avatar_john,
        R.drawable.avatar_sabila,
        R.drawable.avatar_borino,
        R.drawable.avatar_afrin,
        R.drawable.avatar_adil,
        R.drawable.avatar_bristy,
        R.drawable.avatar_borsha,
        R.drawable.avatar_borino2,
    )

    fun forTitle(title: String?, isGroup: Boolean): Int {
        if (isGroup) {
            return R.drawable.avatar_group
        }
        val hash = title?.hashCode() ?: 0
        return people[Math.floorMod(hash, people.size)]
    }
}

@Composable
fun UserAvatar(
    avatarUrl: String?,
    fallbackRes: Int,
    size: Dp,
    modifier: Modifier = Modifier,
    online: Boolean = false,
) {
    Box(modifier = modifier.size(size)) {
        if (!avatarUrl.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = avatarUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
                loading = { AvatarFallback(fallbackRes) },
                error = { AvatarFallback(fallbackRes) },
            )
        } else {
            AvatarFallback(fallbackRes)
        }
        if (online) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(OnlineGreen)
                    .border(1.5.dp, Color.White, CircleShape),
            )
        }
    }
}

@Composable
private fun AvatarFallback(fallbackRes: Int) {
    Image(
        painter = painterResource(fallbackRes),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
    )
}
