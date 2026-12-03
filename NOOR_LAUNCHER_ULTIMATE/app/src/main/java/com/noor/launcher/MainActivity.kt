package com.noor.launcher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Navy = Color(0xFF071426)
private val Blue = Color(0xFF1677FF)
private val Cyan = Color(0xFF36D9FF)
private val Pearl = Color(0xFFF4F8FF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NoorHome() }
    }
}

@Composable
fun NoorHome() {
    var selectedTab by remember { mutableStateOf("الرئيسية") }
    var showApps by remember { mutableStateOf(false) }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Blue,
            secondary = Cyan,
            background = Navy,
            surface = Color(0xFF10243D),
            onBackground = Pearl,
            onSurface = Pearl
        )
    ) {
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0xFF102B50), Navy, Color(0xFF050D19)))
            )
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("NOOR", color = Cyan, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                    Icon(Icons.Default.Settings, contentDescription = "الإعدادات", tint = Pearl)
                }
                Spacer(Modifier.height(42.dp))
                Text("10:22", fontSize =  sixtySp, color = Pearl, fontWeight = FontWeight.Light)
                Text("الجمعة • ٤ ديسمبر", color = Color(0xFFB9CBE0), fontSize = 14.sp)
                Spacer(Modifier.height(28.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0x553B8DFF)),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AccountBalance, contentDescription = null, tint = Cyan)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("الصلاة القادمة", color = Pearl, fontWeight = FontWeight.SemiBold)
                            Text("المغرب • مثال تجريبي", color = Color(0xFFD4E5F8), fontSize = 13.sp)
                        }
                        Text("--:--", color = Pearl, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(26.dp))
                Text("اختصاراتك", color = Pearl, modifier = Modifier.align(Alignment.Start))
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NoorShortcut("القرآن", Icons.Default.MenuBook, Modifier.weight(1f))
                    NoorShortcut("القبلة", Icons.Default.Explore, Modifier.weight(1f))
                    NoorShortcut("الأذكار", Icons.Default.AutoAwesome, Modifier.weight(1f))
                    NoorShortcut("نور AI", Icons.Default.AutoAwesome, Modifier.weight(1f))
                }
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier.fillMaxWidth().background(Color(0x55334C6C), RoundedCornerShape(28.dp)).padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { selectedTab = "الهاتف" }) { Icon(Icons.Default.Call, null, tint = Cyan) }
                    IconButton(onClick = { selectedTab = "البحث" }) { Icon(Icons.Default.Search, null, tint = Pearl) }
                    IconButton(onClick = { showApps = !showApps }) { Icon(Icons.Default.GridView, null, tint = Pearl) }
                    IconButton(onClick = { selectedTab = "الكاميرا" }) { Icon(Icons.Default.CameraAlt, null, tint = Pearl) }
                }
                if (showApps) {
                    Spacer(Modifier.height(10.dp))
                    Text("درج التطبيقات قيد التطوير — هذه نسخة تأسيسية", color = Color(0xFFB9CBE0), fontSize = 12.sp)
                }
            }
        }
    }
}

private val sixtySp =  sixtySpValue()

private fun sixtySpValue() = 60.sp

@Composable
private fun NoorShortcut(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.background(Color(0x553B8DFF), RoundedCornerShape(18.dp)).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = Cyan, modifier = Modifier.size(25.dp))
        Spacer(Modifier.height(7.dp))
        Text(label, color = Pearl, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}
