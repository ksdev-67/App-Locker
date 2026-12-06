package ks.dev.applocker.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

const val BRAND_OWNER = "KS"
const val BRAND_DEV = "Kaviru Sadil"

/** The KS owner logo (res/drawable/ks_brand.png). Falls back to a "KS" badge if the file is missing. */
@Composable
fun BrandMark(size: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val id = remember { ctx.resources.getIdentifier("ks_brand", "drawable", ctx.packageName) }
    if (id != 0) {
        Image(
            painter = painterResource(id),
            contentDescription = "KS logo",
            modifier = modifier.size(size)
        )
    } else {
        Box(
            modifier.size(size).clip(CircleShape)
                .background(Brush.linearGradient(listOf(Accent, Violet))),
            contentAlignment = Alignment.Center
        ) {
            Text("KS", color = Color.White, fontSize = (size.value * 0.36f).sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Small glass pill: logo + "Owned by KS / Developed by Kaviru Sadil". */
@Composable
fun BrandFooter(modifier: Modifier = Modifier) {
    Row(
        modifier.glass(RoundedCornerShape(26.dp), strength = 0.8f)
            .padding(start = 10.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BrandMark(30.dp)
        Spacer(Modifier.width(10.dp))
        Column {
            Text("Owned by $BRAND_OWNER", color = TextHi, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text("Developed by $BRAND_DEV", color = TextLo, fontSize = 11.sp)
        }
    }
}

/** Larger About card for Settings. */
@Composable
fun BrandCard(modifier: Modifier = Modifier) {
    GlassCard(modifier.fillMaxWidth(), RoundedCornerShape(26.dp), strength = 1.1f) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BrandMark(64.dp)
            Spacer(Modifier.height(12.dp))
            Text("Owned by $BRAND_OWNER", color = TextHi, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                "Developed by $BRAND_DEV", color = TextLo, fontSize = 14.sp,
                modifier = Modifier.padding(top = 2.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text("App Locker 1.0", color = TextHi, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text("© 2026 KS. All rights reserved.", color = TextLo, fontSize = 11.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                "Your password and answer are stored only on this phone, as salted hashes.",
                color = TextLo, fontSize = 11.sp, textAlign = TextAlign.Center
            )
        }
    }
}
