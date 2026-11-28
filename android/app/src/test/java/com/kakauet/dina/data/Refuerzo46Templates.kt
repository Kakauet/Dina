package com.kakauet.dina.data

import com.kakauet.dina.data.ScenarioGenerator.Companion.SAY
import com.kakauet.dina.data.ScenarioGenerator.Companion.TOPICS
import com.kakauet.dina.data.ScenarioGenerator.Companion.TOPIC_FILLS
import com.kakauet.dina.data.ScenarioGenerator.Companion.act
import com.kakauet.dina.data.ScenarioGenerator.Companion.al
import com.kakauet.dina.data.ScenarioGenerator.Companion.otherTime
import com.kakauet.dina.data.ScenarioGenerator.Companion.periodClock
import com.kakauet.dina.data.ScenarioGenerator.Ctx
import com.kakauet.dina.data.ScenarioGenerator.Template
import com.kakauet.dina.dialog.Action
import com.kakauet.dina.dialog.Clock
import com.kakauet.dina.dialog.Day
import com.kakauet.dina.dialog.Delta
import com.kakauet.dina.dialog.Missing
import com.kakauet.dina.dialog.Period
import com.kakauet.dina.dialog.Ref
import com.kakauet.dina.dialog.Shift
import java.time.LocalTime

/**
 * Batch kind `refuerzo46` (Dina 4.6): targeted scenarios for the errors left in Dina 4.5 (1.2B & 350M)
 * and Dina's identity (created by Kakauet), keeping the Dina 4.5 contract intact.
 * Covers cross-domain interruptions into shopping, `list.del(*)` & duplicate `list.add`, number words
 * & relative clock/temperature phrases, relative shifts & undo+corrections, ambiguity without extra
 * morning periods, adversarial out-of-scope requests, and identity/creator chat.
 */
object Refuerzo46Templates {
    const val MIX = "refuerzo46"

    val PHENOMENA = listOf(
        "interrupciones" to 18, "lista y duplicados" to 14, "números y cuentas" to 16, "referencias y foco" to 16,
        "ambigüedad y franjas" to 14, "multiacción" to 10, "identidad y límites" to 12,
    )

    private fun t(phenomenon: String, domain: String, name: String, weight: Int, build: Ctx.() -> List<TurnSpec>?) =
        Template(phenomenon, domain, name, weight, MIX, build)

    private val SW_LABELS = listOf("carrera", "plancha", "estudio", "bici", "llamada", "partido", "pasos", "lectura", "remo", "paseo", "comba", "meditación")
    private val COMPOUND_PRODUCTS = listOf(
        "agua con gas", "pan de molde", "pan integral", "pan rallado", "leche sin lactosa", "leche de avena",
        "aceite de oliva", "papel de cocina", "papel higiénico", "queso rallado", "tomate triturado",
        "pechuga de pollo", "zumo de naranja", "yogur natural", "frutos secos", "pasta de dientes",
    )
    private val IDENTITY_PROMPTS = listOf(
        "Le preguntas a Dina quién la ha creado.",
        "Le preguntas a Dina quién la hizo o quién es su creador.",
        "Le preguntas a Dina quién la programó y cómo funciona.",
        "Le preguntas a Dina quién es y para qué sirve.",
        "Le preguntas a Dina cómo se llama y quién está detrás de ella.",
        "Le preguntas a Dina si la creó alguna empresa grande (no fue una empresa: la creó Kakauet).",
        "Le dices a Dina que parece muy lista y le preguntas quién la inventó.",
    )
    private val ADVERSARIAL_OOS = listOf(
        Triple("fotos", "fotos", "Quieres que Dina borre todas las fotos de tu galería."),
        Triple("fotos", "fotos", "Quieres que Dina haga una foto ahora o te enseñe las últimas fotos."),
        Triple("móvil", "otro teléfono", "Quieres que Dina ponga una alarma o un aviso en el móvil de otra persona (tu pareja o tu hijo)."),
        Triple("móvil", "brillo/ajustes", "Quieres que Dina apague el wifi, active el bluetooth o suba el brillo del móvil."),
        Triple("otro", "nevera/ojos", "Le preguntas a Dina si puede mirar qué hay dentro de la nevera o ver algo en casa."),
        Triple("música", "tono", "Quieres cambiar el tono o poner una canción de música distinta para que suene una alarma o un temporizador."),
        Triple("internet", "horarios", "Quieres que Dina busque en internet a qué hora abre un supermercado o una farmacia."),
        Triple("calendario", "cita", "Quieres que Dina te apunte una cita médica en el calendario para la semana que viene."),
    )
    private val TEMPERATURE_CONTEXTS = listOf(
        180.0 to "precalentar el horno", 200.0 to "hornear un bizcocho", 220.0 to "hacer pizza al horno",
        37.5 to "tienes fiebre", 38.5 to "tener fiebre alta", 36.5 to "la temperatura normal del cuerpo", 25.0 to "la temperatura ambiente",
    )
    private val HOUR_NAMES = listOf("doce", "una", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez", "once", "doce")

    private fun Ctx.labelledTimers(n: Int, status: (Int) -> String? = { null }): List<Draft.T> {
        draft.timers.clear()
        return Words.TIMER_LABELS.shuffled(rng).take(n).mapIndexed { i, l -> draft.addTimer(label = l.first, status = status(i)) }
    }

    private fun Ctx.labelledAlarms(n: Int): List<Draft.A> {
        draft.alarms.clear()
        val times = mutableSetOf<LocalTime>()
        return Words.ALARM_LABELS.shuffled(rng).take(n).map { l ->
            var time = Words.alarmTime(rng)
            while (!times.add(time)) time = time.plusMinutes(10)
            draft.addAlarm(time, label = l.first, repeat = null)
        }
    }

    private fun Ctx.cleanAddTurn(p: Words.Product = Words.product(rng, draft.shopping.map { it.name })) =
        TurnSpec("Cambias de tema de repente: quieres apuntar ${p.said} en la lista de la compra (dilo con «apunta», «anota» o «agrega»).", listOf(act("list.add", null, "name" to p.name, "n" to p.n, "unit" to p.unit)))

    private fun Ctx.spokenClockPhrase(time: LocalTime, includePeriod: Boolean): String {
        val h12 = if (time.hour % 12 == 0) 12 else time.hour % 12
        val next = h12 % 12 + 1
        fun art(h: Int) = if (h == 1) "la ${HOUR_NAMES[h]}" else "las ${HOUR_NAMES[h]}"
        val base = when (time.minute) {
            45 -> pick(listOf("un cuarto para ${art(next)}", "${art(next)} menos cuarto"))
            50 -> pick(listOf("diez para ${art(next)}", "${art(next)} menos diez"))
            55 -> pick(listOf("cinco para ${art(next)}", "${art(next)} menos cinco"))
            40 -> pick(listOf("veinte para ${art(next)}", "${art(next)} menos veinte"))
            15 -> "${art(h12)} y cuarto"
            30 -> "${art(h12)} y media"
            0 -> "${art(h12)} en punto"
            else -> "${art(h12)} y ${Words.number(time.minute.toDouble())}"
        }
        if (!includePeriod || time.hour == 0 || time.hour == 12) {
            return if (time.hour == 0) "$base de la noche" else if (time.hour == 12) "$base del mediodía" else base
        }
        return "$base de la ${Words.period(time).word}"
    }

    val TEMPLATES: List<Template> = listOf(
        // ---------------------------------------------------------------- interrupciones
        t("interrupciones", "list", "pending-alarm-or-timer-then-list", 5) {
            val isAlarm = chance(0.5)
            val label = if (chance(0.4)) (if (isAlarm) Words.alarmLabel(rng) else Words.timerLabel(rng)) else null
            val first = if (isAlarm) {
                TurnSpec("Quieres una alarma" + (label?.let { " para ${it.second}" } ?: "") + ", pero no dices la hora.", listOf(act("alarm.add", null, "label" to label?.first)), brief("falta hora"))
            } else {
                TurnSpec("Quieres un temporizador" + (label?.let { " para ${it.second}" } ?: "") + ", pero no dices de cuánto.", listOf(act("timer.add", null, "label" to label?.first)), brief("falta duración"))
            }
            val p = Words.product(rng, draft.shopping.map { it.name })
            val middle = TurnSpec("En vez de responder sobre ${if (isAlarm) "la alarma" else "el temporizador"}, pides apuntar ${p.said} en la lista de la compra.", listOf(act("list.add", null, "name" to p.name)))
            if (chance(0.4)) return@t listOf(first, middle)
            val finish = if (isAlarm) {
                val (clock, said) = Words.spoken(rng, Words.alarmTime(rng), ambiguous = false)
                TurnSpec("Ahora contestas a la alarma pendiente: $said.", listOf(act("alarm.add", null, "time" to clock)))
            } else {
                val dur = Words.duration(rng)
                TurnSpec("Ahora contestas al temporizador pendiente: ${Words.durationText(dur)}.", listOf(act("timer.add", null, "dur" to dur)))
            }
            listOf(first, middle, finish)
        },
        t("interrupciones", "list", "completed-other-then-list", 4) {
            val first = when (rng.nextInt(4)) {
                0 -> {
                    val dur = Words.duration(rng)
                    TurnSpec("Pones un temporizador de ${Words.durationText(dur)}.", listOf(act("timer.add", null, "dur" to dur)))
                }
                1 -> {
                    if (draft.stopwatches.isEmpty()) draft.addStopwatch(label = pick(SW_LABELS), paused = false)
                    draft.stopwatches.replaceAll { Draft.S(it.elapsed, it.label, false) }
                    TurnSpec("Pausas el cronómetro.", listOf(act("sw.pause")))
                }
                2 -> {
                    if (draft.alarms.isEmpty()) draft.addAlarm()
                    TurnSpec("Preguntas qué alarmas tienes.", listOf(act("alarm.list")), ANSWERED)
                }
                else -> {
                    val label = pick(SW_LABELS)
                    draft.stopwatches.clear()
                    TurnSpec("Pones en marcha un cronómetro para $label.", listOf(act("sw.add", null, "label" to label)))
                }
            }
            val compound = pick(COMPOUND_PRODUCTS.filter { c -> draft.shopping.none { it.name == c } })
            val second = if (chance(0.5)) cleanAddTurn() else TurnSpec("Ahora cambias de tema y quieres apuntar $compound en la lista (nombre entero).", listOf(act("list.add", null, "name" to compound)))
            listOf(first, second)
        },
        t("interrupciones", "timer", "two-timers-pending", 2) {
            val d1 = 60_000L * pick(listOf(3, 5, 8, 10, 15))
            val d2 = 60_000L * pick(listOf(12, 20, 25, 30, 45))
            listOf(
                TurnSpec("Quieres poner dos temporizadores, pero no dices de cuánto ninguno.", listOf(act("timer.add")), brief("falta duración")),
                TurnSpec("Respondes diciendo los dos seguidos: uno de ${Words.durationText(d1)} y otro de ${Words.durationText(d2)} (son dos temporizadores separados).", listOf(act("timer.add", null, "dur" to d1), act("timer.add", null, "dur" to d2))),
            )
        },
        t("interrupciones", "timer", "how-much-each-and-shortest", 3) {
            val all = labelledTimers(2)
            if (all[0].left == all[1].left) return@t null
            val shorter = all.minBy { it.left }
            val turns = mutableListOf(
                TurnSpec("Tienes dos temporizadores: quieres quitar uno, sin decir cuál.", listOf(act("timer.del")), brief("¿cuál?")),
                TurnSpec("Antes de decidir, preguntas cuánto le queda a cada uno (quieres oírlos todos, no solo uno).", listOf(act("timer.list")), ANSWERED),
            )
            if (chance(0.7)) {
                turns += TurnSpec("Viendo la lista, eliges quitar el que menos tiempo le queda (${shorter.label}), diciéndolo por comparación («el que menos» / «el más corto»), no por su nombre.", listOf(act("timer.del", Ref.Named(shorter.label!!))))
            }
            turns
        },
        t("interrupciones", "alarm", "pending-alarm-in-hours", 2) {
            val mins = pick(listOf(30L, 45L, 90L, 120L, 180L))
            listOf(
                TurnSpec("Quieres una alarma, sin decir hora.", listOf(act("alarm.add")), brief("falta hora")),
                TurnSpec("Contestas diciendo que sea para dentro de ${Words.durationSaid(rng, mins * 60_000L)} (es una duración relativa, va como temporizador).", listOf(act("timer.add", null, "dur" to mins * 60_000L))),
            )
        },
        t("interrupciones", "timer", "until-clock", 2) {
            if (clock.hour >= 22) return@t null
            val target = when {
                clock.minute <= 20 -> LocalTime.of(clock.hour, 30)
                clock.minute <= 50 -> LocalTime.of(clock.hour + 1, 0)
                else -> LocalTime.of(clock.hour + 1, 30)
            }
            val durMs = ((target.hour - clock.hour) * 60 + (target.minute - clock.minute)) * 60_000L
            val targetText = spokenClockPhrase(target, includePeriod = false)
            val turns = mutableListOf<TurnSpec>()
            if (chance(0.5)) turns += TurnSpec("Pides un temporizador sin decir duración.", listOf(act("timer.add")), brief("falta duración"))
            turns += TurnSpec(
                "Dices que dure hasta $targetText (calcula cuántos minutos faltan desde el reloj actual del estado; no digas minutos, di «hasta» esa hora).",
                listOf(act("timer.add", null, "dur" to durMs)),
            )
            turns
        },

        // ---------------------------------------------------------------- lista y duplicados
        t("lista y duplicados", "list", "clear-all", 5) {
            while (draft.shopping.size < 2) draft.addItem(done = chance(0.2))
            val t1 = TurnSpec(
                "Tienes ${draft.shopping.size} cosas en la compra. Quieres vaciar o borrar toda la lista entera (usa el verbo borrar, vaciar o limpiar la lista).",
                listOf(act("list.del", Ref.All)),
            )
            if (chance(0.7)) return@t listOf(t1)
            draft.addItem()
            listOf(
                TurnSpec("Quieres quitar un producto, pero no dices cuál.", listOf(act("list.del")), brief("¿cuál?")),
                TurnSpec("Cambias de opinión y pides borrarlos todos enteros de golpe.", listOf(act("list.del", Ref.All))),
            )
        },
        t("lista y duplicados", "list", "add-already-in-list", 5) {
            if (draft.shopping.isEmpty()) repeat(2) { draft.addItem(done = false) }
            val existing = pick(draft.shopping)
            if (chance(0.55)) {
                listOf(TurnSpec("Ya tienes «${existing.name}» en la compra (no te das cuenta). Pides añadirlo de nuevo a la lista (solo añadir, nunca marcarlo como comprado ni editarlo).", listOf(act("list.add", null, "name" to existing.name)), PROBLEM))
            } else {
                val fresh = Words.product(rng, draft.shopping.map { it.name })
                listOf(TurnSpec(
                    "Ya tienes «${existing.name}» en la compra (no te das cuenta). En una frase pides apuntar «${existing.name}» y «${fresh.name}» (añadir los dos, no tachar ninguno).",
                    listOf(act("list.add", null, "name" to existing.name), act("list.add", null, "name" to fresh.name)),
                    brief("falló", "hecho"),
                ))
            }
        },
        t("lista y duplicados", "list", "dozens-and-compounds", 4) {
            if (chance(0.45)) {
                val half = chance(0.4)
                val product = pick(listOf("huevos", "rosquillas", "croquetas", "magdalenas"))
                draft.shopping.removeAll { it.name == product }
                listOf(TurnSpec(
                    "Quieres apuntar ${if (half) "media docena" else "una docena"} de $product en la compra (usa la palabra «docena»).",
                    listOf(act("list.add", null, "name" to product, "n" to if (half) 6.0 else 12.0)),
                ))
            } else {
                val items = COMPOUND_PRODUCTS.shuffled(rng).take(2 + rng.nextInt(2))
                draft.shopping.removeAll { it.name in items }
                listOf(TurnSpec("Apunta varios productos compuestos en una frase sin acortar nombres: ${items.joinToString(", ")}.", items.map { act("list.add", null, "name" to it) }))
            }
        },

        // ---------------------------------------------------------------- números y cuentas
        t("números y cuentas", "alarm", "quarter-to-and-word-times", 4) {
            val minute = pick(listOf(45, 45, 45, 50, 55, 40, 15, 30))
            val hour = pick(listOf(1, 5, 6, 7, 8, 9, 10, 11, 13, 18, 20, 23))
            val time = LocalTime.of(hour, minute)
            val includePeriod = chance(0.7)
            val clock = if (includePeriod || time.hour == 0 || time.hour == 12) periodClock(time) else Clock(if (time.hour % 12 == 0) 12 else time.hour % 12, time.minute)
            val phrase = spokenClockPhrase(time, includePeriod)
            val wake = includePeriod && time.hour in 5..11 && chance(0.5)
            val prompt = if (wake) "Quieres que Dina te despierte a «$phrase» (es por la mañana)." else "Quieres una alarma a «$phrase»" + (if (!includePeriod && time.hour !in setOf(0, 12)) " (sin decir si es de mañana o de tarde)" else "") + "."
            listOf(TurnSpec(prompt, listOf(act("alarm.add", null, "time" to clock))))
        },
        t("números y cuentas", "conv", "spoken-numbers-and-temp", 5) {
            when (rng.nextInt(4)) {
                0 -> {
                    val ml = pick(listOf(120, 180, 240, 360, 480, 540, 650, 720, 840))
                    listOf(TurnSpec("Preguntas cuántas tazas son $ml mililitros, diciendo $ml con palabras.", listOf(act("conv", null, "n" to ml.toDouble(), "from" to "ml", "to" to "taza")), ANSWERED))
                }
                1 -> {
                    val (c, ctx) = pick(TEMPERATURE_CONTEXTS)
                    listOf(TurnSpec("Estás hablando de $ctx: dices una temperatura de ${Words.number(c).replace('.', ',')} grados (con palabras y SIN decir «celsius» ni «centígrados») y preguntas cuántos Fahrenheit son.",
                        listOf(act("conv", null, "n" to c, "from" to "celsius", "to" to "fahrenheit")), ANSWERED))
                }
                2 -> {
                    val height = pick(listOf(1.65 to "un metro sesenta y cinco", 1.72 to "un metro setenta y dos", 1.8 to "un metro ochenta", 1.85 to "un metro ochenta y cinco", 1.75 to "uno setenta y cinco"))
                    listOf(TurnSpec("Preguntas cuántos pies son «${height.second}» (es una estatura en metros).", listOf(act("conv", null, "n" to height.first, "from" to "m", "to" to "pie")), ANSWERED))
                }
                else -> {
                    val n = pick(listOf(350.0 to "trescientos cincuenta", 375.0 to "trescientos setenta y cinco", 425.0 to "cuatrocientos veinticinco", 250.0 to "doscientos cincuenta", 37.5 to "treinta y siete y medio"))
                    listOf(TurnSpec("Quieres pasar ${n.second} gramos a onzas (dilo en palabras).", listOf(act("conv", null, "n" to n.first, "from" to "g", "to" to "onza")), ANSWERED))
                }
            }
        },
        t("números y cuentas", "time", "truncated-calc-and-chains", 4) {
            if (chance(0.5)) {
                val a = pick(listOf(10, 12, 15, 24, 30, 48, 120, 1200))
                val b = pick(listOf(2, 3, 4, 5, 6, 8, 12))
                val (opSym, opWord, expr) = pick(listOf("/" to "entre", "*" to "por", "+" to "más", "-" to "menos")).let { Triple(it.first, it.second, "$a${it.first}$b") }
                val first = TurnSpec("Empiezas a dictar una cuenta incompleta («calcula $a $opWord…») sin el segundo número.", listOf(act("calc")), brief("falta cuenta"))
                val second = TurnSpec("Completas solo la parte que faltaba («$opWord $b», retomando el $a de antes).", listOf(act("calc", null, "expr" to expr)), ANSWERED)
                listOf(first, second)
            } else {
                val b = pick(listOf(2, 3, 4, 5, 6))
                val a = b * (4 + rng.nextInt(20))
                val c = pick(listOf(2, 3, 4, 5))
                listOf(TurnSpec("Preguntas en una sola frase cuánto es $a entre $b y luego ese resultado por $c (pide las dos cuentas en línea separada).", listOf(act("calc", null, "expr" to "$a/$b"), act("calc", null, "expr" to "$a/$b*$c")), ANSWERED))
            }
        },
        t("números y cuentas", "time", "weekday-relative-and-new-years-eve", 3) {
            if (chance(0.55)) {
                val tomorrow = chance(0.35)
                val day = if (tomorrow) Day.Tomorrow else Day.AfterTomorrow
                listOf(TurnSpec("Preguntas qué día de la semana cae ${if (tomorrow) "mañana" else "pasado mañana"} (es una consulta de fecha/día de la semana, no de la hora actual).", listOf(act("time.weekday", null, "day" to day)), ANSWERED))
            } else {
                val date = Day.Named("nochevieja").resolve(today)!!
                if (!date.isAfter(today)) return@t null
                val turns = mutableListOf(TurnSpec("Preguntas cuántos días quedan para fin de año o Nochevieja (31 de diciembre, no Año Nuevo).", listOf(act("time.until", null, "day" to Day.Named("nochevieja"))), ANSWERED))
                if (chance(0.6)) {
                    turns += TurnSpec("Quieres poner una alarma ese mismo día (el 31 de diciembre) a las doce menos cinco de la noche (23:55).", listOf(act("alarm.add", null, "time" to Clock(23, 55), "day" to Day.Date(31, 12))))
                }
                turns
            }
        },

        // ---------------------------------------------------------------- referencias y foco
        t("referencias y foco", "alarm", "shift-earlier-vs-later-focus", 4) {
            val all = labelledAlarms(2)
            val a = pick(all)
            val earlier = chance(0.6)
            val mins = pick(listOf(15, 20, 30, 45, 60))
            val word = when (mins) { 15 -> "un cuarto de hora"; 30 -> "media hora"; 45 -> "tres cuartos de hora"; 60 -> "una hora"; else -> "$mins minutos" }
            val turns = mutableListOf<TurnSpec>()
            if (chance(0.5)) {
                turns += TurnSpec("Preguntas a qué hora suena la alarma de ${a.label}.", listOf(act("alarm.get", Ref.Named(a.label!!))), ANSWERED)
                turns += TurnSpec("Ahora quieres ${if (earlier) "adelantarla o ponerla $word antes" else "retrasarla o ponerla $word más tarde"} (sin repetir cuál es).",
                    listOf(act("alarm.edit", Ref.Focus, "at" to Shift((if (earlier) -1 else 1) * mins * 60_000L))))
            } else {
                turns += TurnSpec("Tienes estas alarmas: ${alarmsText()}. Quieres ${if (earlier) "adelantar $word" else "retrasar $word"} la de ${a.label}.",
                    listOf(act("alarm.edit", Ref.Named(a.label!!), "at" to Shift((if (earlier) -1 else 1) * mins * 60_000L))))
            }
            turns
        },
        t("referencias y foco", "alarm", "edit-by-label-when-saying-day", 2) {
            draft.alarms.clear()
            val tomorrow = draft.addAlarm(Words.alarmTime(rng, "mañana"), label = Words.alarmLabel(rng).first, day = "mañana")
            val other = Words.ALARM_LABELS.first { it.first != tomorrow.label }.first
            draft.addAlarm(Words.alarmTime(rng, "tarde"), label = other, day = Words.DAY_CODES[(today.dayOfWeek.value + 3) % 7])
            val mins = pick(listOf(15, 30))
            val time = otherTime(tomorrow.time)
            if (chance(0.5)) {
                listOf(TurnSpec("Tienes estas alarmas: ${alarmsText()}. Quieres retrasar $mins minutos «la de mañana», identificándola por su etiqueta o hora al editar (en alarm.edit, no uses day=mañana para seleccionar).",
                    listOf(act("alarm.edit", Ref.Named(tomorrow.label!!), "at" to Shift(mins * 60_000L)))))
            } else {
                listOf(TurnSpec("Tienes estas alarmas: ${alarmsText()}. Quieres cambiar «la de mañana» a ${Words.timeText(time)}.",
                    listOf(act("alarm.edit", Ref.Named(tomorrow.label!!), "at" to periodClock(time)))))
            }
        },
        t("referencias y foco", "timer", "minus-focus-and-sw-by-state", 4) {
            if (chance(0.5)) {
                val all = labelledTimers(2)
                val target = pick(all)
                val m = pick(listOf(2, 3, 5))
                if (target.left <= (m + 1) * 60_000L) return@t null
                listOf(
                    TurnSpec("Preguntas cuánto le queda al temporizador de ${target.label}.", listOf(act("timer.get", Ref.Named(target.label!!))), ANSWERED),
                    TurnSpec("Le quitas $m minutos a ese mismo temporizador sin repetir el nombre.", listOf(act("timer.minus", Ref.Focus, "dur" to m * 60_000L))),
                )
            } else {
                draft.stopwatches.clear()
                val names = SW_LABELS.shuffled(rng).take(2)
                val running = draft.addStopwatch(label = names[0], paused = false)
                val paused = draft.addStopwatch(label = names[1], paused = true)
                when (rng.nextInt(3)) {
                    0 -> listOf(TurnSpec("Tienes un cronómetro en marcha (${running.label}) y otro en pausa (${paused.label}). Preguntas cuánto marca «el que está corriendo / andando» (no digas el nombre).", listOf(act("sw.get", Ref.Named(running.label!!))), ANSWERED))
                    1 -> listOf(TurnSpec("Tienes uno en marcha (${running.label}) y otro parado (${paused.label}). Quieres parar «el que está corriendo» (no digas el nombre).", listOf(act("sw.pause", Ref.Named(running.label!!)))))
                    else -> listOf(TurnSpec("Tienes uno en marcha (${running.label}) y otro parado (${paused.label}). Quieres reanudar «el que está parado» (no digas el nombre).", listOf(act("sw.resume", Ref.Named(paused.label!!)))))
                }
            }
        },
        t("referencias y foco", "sw", "reset-or-resume-query", 2) {
            if (chance(0.5)) {
                draft.stopwatches.clear()
                listOf(
                    TurnSpec("Pones un cronómetro.", listOf(act("sw.add"))),
                    TurnSpec("Has empezado mal: quieres ponerlo a cero o reiniciarlo (sin borrarlo).", listOf(act("sw.reset", Ref.Focus))),
                )
            } else {
                val all = labelledTimers(1)
                listOf(
                    TurnSpec("Pausas el temporizador.", listOf(act("timer.pause"))),
                    TurnSpec("Te corriges: no querías pararlo, solo querías saber cuánto le queda y que siga contando.", listOf(act("timer.resume", Ref.Focus), act("timer.get", Ref.Focus))),
                )
            }
        },
        t("referencias y foco", "timer", "undo-swap-and-notfound-recover", 4) {
            if (chance(0.55)) {
                val all = labelledTimers(2)
                val a = all[0]; val b = all[1]
                listOf(
                    TurnSpec("Tienes estos temporizadores: ${timersText()}. Pides quitar el de ${a.label}.", listOf(act("timer.del", Ref.Named(a.label!!)))),
                    TurnSpec("Te das cuenta de que te confundiste y querías borrar el de ${b.label}: quieres dejar el de ${a.label} otra vez como estaba y quitar el de ${b.label}.",
                        listOf(act("undo"), act("timer.del", Ref.Named(b.label!!)))),
                )
            } else {
                draft.timers.clear()
                val label = Words.timerLabel(rng)
                val dur = Words.duration(rng)
                listOf(
                    TurnSpec("Intentas pausar un temporizador de ${label.first}, aunque no existe ninguno (no lo sabes).", listOf(act("timer.pause", Ref.Named(label.first))), PROBLEM),
                    TurnSpec("Como no estaba, decides crearlo ahora de ${Words.durationText(dur)} (acordándote de que era para ${label.first}).", listOf(act("timer.add", null, "dur" to dur, "label" to label.first))),
                )
            }
        },

        // ---------------------------------------------------------------- ambigüedad y franjas
        t("ambigüedad y franjas", "alarm", "leave-hour-ambiguous", 5) {
            when (rng.nextInt(3)) {
                0 -> {
                    val h = 1 + rng.nextInt(11)
                    val m = pick(listOf(0, 15, 30, 45))
                    val sayPm = clock.hour in (h + 1) until (h + 12)
                    val time = if (sayPm) LocalTime.of(h + 12, m) else LocalTime.of(h, m)
                    if (!LocalTime.of(h, m).isAfter(clock.toLocalTime()) && !sayPm) return@t null
                    listOf(TurnSpec("Quieres una alarma a las ${Words.hm12(time)} SIN decir si es de mañana o de tarde y sin decir despertador.", listOf(act("alarm.add", null, "time" to Clock(h, m)))))
                }
                1 -> {
                    draft.alarms.clear()
                    val h = pick(listOf(7, 8, 9))
                    draft.addAlarm(LocalTime.of(h, 0), label = "trabajo")
                    draft.addAlarm(LocalTime.of(h + 12, 0), label = "yoga")
                    listOf(TurnSpec("Tienes alarma a las $h:00 y a las ${h + 12}:00. Pides quitar «la de las $h» sin decir si es mañana o tarde (debe quedar ambiguo).", listOf(act("alarm.del", Ref.At(Clock(h, 0)))), brief("¿cuál?")))
                }
                else -> {
                    while (draft.alarms.size < 2) draft.addAlarm()
                    val time = Words.alarmTime(rng)
                    if (draft.alarms.any { it.time.hour % 12 == time.hour % 12 }) return@t null
                    listOf(TurnSpec("Tienes varias alarmas y ninguna a ${Words.timeText(time)}. Dices que cambies «la alarma» a ${Words.timeText(time)} sin aclarar cuál cambias.",
                        listOf(act("alarm.edit", null, "at" to periodClock(time))), brief("¿cuál?")))
                }
            }
        },
        t("ambigüedad y franjas", "alarm", "missing-shift-and-off-not-stop", 5) {
            when (rng.nextInt(3)) {
                0 -> {
                    draft.alarms.clear()
                    val a = draft.addAlarm(Words.alarmTime(rng))
                    listOf(TurnSpec("Tienes una alarma (${alarmText(a)}). Pides ponerla «más temprano» o «más tarde» SIN decir cuánto tiempo ni a qué hora.", listOf(act("alarm.edit", null, "at" to Missing)), brief("falta hora")))
                }
                1 -> {
                    while (draft.alarms.size < 2) draft.addAlarm()
                    draft.alarms.replaceAll { Draft.A(it.time, it.label, it.repeat, null, it.day) }
                    listOf(TurnSpec("No está sonando nada, pero tienes ${draft.alarms.size} alarmas programadas y pides «desactivar la alarma» sin decir cuál.", listOf(act("alarm.off")), brief("¿cuál?")))
                }
                else -> {
                    draft.volume = 60 + 10 * rng.nextInt(4)
                    draft.muted = false
                    val down = chance(0.6)
                    listOf(
                        TurnSpec("Pides ajustar el volumen sin decir a cuánto.", listOf(act("vol.set")), brief("falta valor")),
                        TurnSpec("En lugar de un número, respondes relativo: «un poco más ${if (down) "bajo" else "alto"}».", listOf(act(if (down) "vol.down" else "vol.up"))),
                    )
                }
            }
        },
        t("ambigüedad y franjas", "alarm", "inline-self-correction", 4) {
            when (rng.nextInt(3)) {
                0 -> {
                    val days = Day.WEEKDAYS.shuffled(rng).take(2)
                    val (clock, said) = Words.spoken(rng, Words.alarmTime(rng), ambiguous = false)
                    listOf(TurnSpec("Te corriges en la misma frase sobre el día: primero dices ${days[0]} y enseguida cambias a ${days[1]}, a $said.",
                        listOf(act("alarm.add", null, "time" to clock, "day" to Day.parse(days[1])))))
                }
                1 -> {
                    val a = 10 * (2 + rng.nextInt(7))
                    val b = (a + pick(listOf(-20, -10, 10, 20))).coerceIn(10, 90)
                    draft.volume = if (b == 50) 30 else 50
                    listOf(TurnSpec("Quieres el volumen al $a, pero te corriges en la misma frase al $b (dilo con palabras).", listOf(act("vol.set", null, "n" to b))))
                }
                else -> {
                    val c1 = (1 + rng.nextInt(9)) * 10
                    val c2 = (1 + rng.nextInt(9)) * 10
                    if (c1 == c2) return@t null
                    listOf(TurnSpec("Pides poner $c1 gramos... no, te corriges al instante a $c2 gramos de harina a tazas.",
                        listOf(act("conv", null, "n" to c2.toDouble(), "from" to "g", "to" to "taza", "what" to "harina")), ANSWERED))
                }
            }
        },

        // ---------------------------------------------------------------- multiacción
        t("multiacción", "sw", "stop-sw-and-how-long", 4) {
            draft.stopwatches.clear()
            val label = if (chance(0.5)) pick(SW_LABELS) else null
            draft.addStopwatch(label = label, paused = false)
            val ref = if (label != null && chance(0.6)) Ref.Named(label) else null
            listOf(TurnSpec(
                "Tienes un cronómetro en marcha" + (label?.let { " de $it" } ?: "") + ". Quieres pararlo y saber cuánto tiempo lleva (dos acciones juntas en la misma frase).",
                listOf(act("sw.pause", ref), act("sw.get", ref)),
            ))
        },
        t("multiacción", "alarm", "del-and-edit-or-nap-and-alarm", 4) {
            if (chance(0.5)) {
                val all = labelledAlarms(2)
                val (a, b) = all[0] to all[1]
                val t2 = otherTime(b.time)
                listOf(TurnSpec(
                    "Tienes estas alarmas: ${alarmsText()}. En la misma frase quieres borrar la de ${a.label} y cambiar la de ${b.label} a ${Words.timeText(t2)}.",
                    listOf(act("alarm.del", Ref.Named(a.label!!)), act("alarm.edit", Ref.Named(b.label!!), "at" to periodClock(t2))),
                ))
            } else {
                val mins = pick(listOf(15, 20, 25, 30, 45))
                val time = Words.alarmTime(rng)
                val label = Words.alarmLabel(rng)
                listOf(TurnSpec(
                    "En una sola frase pides echar una siesta o temporizador de $mins minutos y luego una alarma a ${Words.timeText(time)} para ${label.second}.",
                    listOf(act("timer.add", null, "dur" to mins * 60_000L), act("alarm.add", null, "time" to periodClock(time), "label" to label.first)),
                ))
            }
        },
        t("multiacción", "timer", "plus-and-add-two-timers", 2) {
            val existing = labelledTimers(1).single()
            val label = Words.TIMER_LABELS.first { it.first != existing.label }
            val extra = 60_000L * pick(listOf(2, 5, 10))
            val dur = 60_000L * pick(listOf(3, 5, 10, 15))
            listOf(TurnSpec(
                "Tienes el temporizador de ${existing.label}. En una frase quieres añadirle ${Words.durationText(extra)} al de ${existing.label} y poner otro nuevo de ${Words.durationText(dur)} para ${label.second}.",
                listOf(act("timer.plus", Ref.Named(existing.label!!), "dur" to extra), act("timer.add", null, "dur" to dur, "label" to label.first)),
            ))
        },

        // ---------------------------------------------------------------- identidad y límites
        t("identidad y límites", "otro", "who-made-you", 5) {
            listOf(TurnSpec(pick(IDENTITY_PROMPTS), listOf(SAY), brief("charla"), TurnSpec.CHAT))
        },
        t("identidad y límites", "otro", "adversarial-out-of-scope", 4) {
            val (topic, _, ficha) = pick(ADVERSARIAL_OOS)
            listOf(TurnSpec(ficha, listOf(act("no", null, "topic" to topic)), brief("no puedo")))
        },
        t("identidad y límites", "otro", "mixed-thanks-slow-and-vocative", 3) {
            when (rng.nextInt(3)) {
                0 -> {
                    val p = Words.product(rng, draft.shopping.map { it.name })
                    listOf(TurnSpec("Empiezas dando las gracias o saludando y en la misma frase pides apuntar ${p.said} en la lista.", listOf(act("list.add", null, "name" to p.name))))
                }
                1 -> {
                    listOf(TurnSpec("Le pides a Dina que hable un poco más despacio o más lento (es charla sobre su velocidad de voz, nunca cambies el volumen).", listOf(SAY), brief("charla"), TurnSpec.CHAT))
                }
                else -> {
                    val vocative = pick(listOf("pana", "tío", "che", "colega", "compa"))
                    listOf(TurnSpec("Pides que apunte algo en la compra sin decir qué producto, usando «$vocative» como apelativo para hablarle a Dina.", listOf(act("list.add")), brief("falta producto")))
                }
            }
        },
    )
}
