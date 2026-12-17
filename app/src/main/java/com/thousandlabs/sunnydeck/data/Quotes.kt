package com.thousandlabs.sunnydeck.data

import android.content.Context
import java.util.Calendar

/** Citations originales « esprit pirate ». */
object Quotes {
    private val list = listOf(
        "Un rêve qu'on n'ose pas dire à voix haute reste au port.",
        "La mer ne promet rien. C'est pour ça qu'on la traverse.",
        "Un équipage, c'est des gens qui ramènent ton rire quand tu l'as perdu.",
        "Chaque tempête finit par devenir une histoire à raconter.",
        "On ne choisit pas les vagues, on choisit son cap.",
        "Le trésor, c'est souvent le chemin qu'on a eu le courage de prendre.",
        "Tomber n'est pas grave. Rester à terre par peur, si.",
        "Une promesse tenue vaut plus qu'une carte au trésor.",
        "Le plus grand voyage commence par une décision simple : partir.",
        "Avance, même lentement. Le vent finit toujours par tourner.",
        "Les vrais amis ne te demandent pas d'où tu viens, mais où tu vas.",
        "Rire au milieu de la tempête, c'est déjà l'avoir à moitié vaincue.",
        "Ce qu'on protège dit qui on est.",
        "Un cap clair vaut mieux qu'un navire parfait.",
        "La liberté, c'est choisir ses combats et ses compagnons.",
        "Aucune île n'est trop loin pour qui garde la barre.",
        "La faim de découvrir est la meilleure des boussoles.",
        "On grandit à chaque fois qu'on se relève devant les autres.",
        "Ton rêve n'a pas besoin d'être raisonnable, seulement sincère.",
        "Un bon repas partagé répare plus qu'on ne le croit.",
        "Les cicatrices sont les cartes des combats qu'on a gagnés.",
        "Quand le ciel s'assombrit, regarde ton équipage, pas les nuages.",
        "Le courage, c'est d'avoir peur et de lever l'ancre quand même.",
        "La route la plus droite n'est pas toujours la plus belle.",
        "On n'est jamais vraiment perdu tant qu'on a quelqu'un à retrouver.",
        "Chaque jour est une nouvelle mer à explorer.",
        "Garde ta parole comme on garde son navire : avec fierté.",
        "Le soleil se lève toujours pour ceux qui tiennent jusqu'à l'aube.",
        "Rien ne résiste longtemps à une bande qui croit en elle.",
        "Le monde est vaste. Ton rêve peut l'être aussi.",
    )

    fun current(ctx: Context): String {
        val day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        val offset = Prefs.get(ctx).getInt(Prefs.QUOTE_OFFSET, 0)
        return list[((day + offset) % list.size + list.size) % list.size]
    }

    fun next(ctx: Context) {
        val p = Prefs.get(ctx)
        p.edit().putInt(Prefs.QUOTE_OFFSET, p.getInt(Prefs.QUOTE_OFFSET, 0) + 1).apply()
    }
}
