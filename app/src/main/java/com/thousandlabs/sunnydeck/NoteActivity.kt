package com.thousandlabs.sunnydeck

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.thousandlabs.sunnydeck.data.Prefs
import com.thousandlabs.sunnydeck.ui.SunnyColors
import com.thousandlabs.sunnydeck.ui.SunnyTheme
import com.thousandlabs.sunnydeck.widgets.SunnyWidgets

/** Petite fenêtre d'édition de la note rapide (widget, carte d'accueil). */
class NoteActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs.get(this)
        setContent {
            SunnyTheme {
                var text by remember { mutableStateOf(prefs.getString(Prefs.NOTE_TEXT, "") ?: "") }
                Surface(shape = RoundedCornerShape(20.dp), color = SunnyColors.NavyLight) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Note rapide", style = MaterialTheme.typography.titleLarge, color = SunnyColors.Gold)
                        OutlinedTextField(
                            value = text,
                            onValueChange = { text = it },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp),
                            placeholder = { Text("Écrivez votre note") },
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { finish() }) { Text("Annuler") }
                            Button(onClick = {
                                prefs.edit().putString(Prefs.NOTE_TEXT, text).apply()
                                SunnyWidgets.updateAll(this@NoteActivity)
                                finish()
                            }) { Text("Enregistrer") }
                        }
                    }
                }
            }
        }
    }
}
