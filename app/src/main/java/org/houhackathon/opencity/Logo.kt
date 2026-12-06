/* Copyright 2026 HouHackathon-CHP

 Licensed under the Apache License, Version 2.0 (the "License");
 you may not use this file except in compliance with the License.
 You may obtain a copy of the License at

     http://www.apache.org/licenses/LICENSE-2.0

 Unless required by applicable law or agreed to in writing, software
 distributed under the License is distributed on an "AS IS" BASIS,
 WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 See the License for the specific language governing permissions and
 limitations under the License. */

package org.houhackathon.opencity

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Biểu tượng OpenCity: mảnh bản đồ hình ghim vị trí. */
@Composable
fun OpenCityMark(
    size: Dp = 38.dp,
    modifier: Modifier = Modifier
) {
    Image(
        painter = painterResource(R.drawable.opencity_mark),
        contentDescription = null,
        modifier = modifier.size(size)
    )
}

@Composable
fun OpenCityLogo(
    size: Dp = 38.dp,
    showSubtitle: Boolean = true,
    isDarkTheme: Boolean = false,
    modifier: Modifier = Modifier
) {
    val mainColor = if (isDarkTheme) Color.White else OpenCityColors.TextMain
    val subColor = if (isDarkTheme) Color(0xFF94A3B8) else OpenCityColors.TextMuted

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OpenCityMark(size = size)
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Open",
                    color = mainColor,
                    fontSize = (size.value * 0.52f).sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp
                )
                Text(
                    text = "City",
                    color = OpenCityColors.BrandAzure,
                    fontSize = (size.value * 0.52f).sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.5).sp
                )
            }
            if (showSubtitle) {
                Text(
                    text = "Cổng đô thị số",
                    color = subColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.sp
                )
            }
        }
    }
}
