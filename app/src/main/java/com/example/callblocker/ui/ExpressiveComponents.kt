package com.example.callblocker.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Material 3 Expressive segmented group shape (Android 16 Pixel style):
 * generous outer corners (24.dp) and crisp inner corners (4.dp) for grouped list items.
 */
internal fun segmentedListItemShape(index : Int , count : Int) : Shape {
    val outer = 24.dp
    val inner = 4.dp
    return when {
        count <= 1 -> RoundedCornerShape(outer)
        index == 0 -> RoundedCornerShape(
            topStart = outer ,
            topEnd = outer ,
            bottomStart = inner ,
            bottomEnd = inner
        )

        index == count - 1 -> RoundedCornerShape(
            topStart = inner ,
            topEnd = inner ,
            bottomStart = outer ,
            bottomEnd = outer
        )

        else -> RoundedCornerShape(inner)
    }
}

@Composable
internal fun ExpressiveSectionHeader(
    title : String ,
    modifier : Modifier = Modifier
) {
    Text(
        text = title ,
        style = MaterialTheme.typography.titleSmall ,
        fontWeight = FontWeight.SemiBold ,
        color = MaterialTheme.colorScheme.primary ,
        modifier = modifier.padding(start = 12.dp , bottom = 6.dp)
    )
}
