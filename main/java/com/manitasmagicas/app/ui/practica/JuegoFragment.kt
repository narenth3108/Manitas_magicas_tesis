package com.manitasmagicas.app.ui.practica

import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.manitasmagicas.app.R
import com.manitasmagicas.app.databinding.FragmentJuegoBinding
import com.manitasmagicas.app.ui.registro.FotoPerfil
import com.manitasmagicas.app.ui.sesion.SesionViewModel
import kotlinx.coroutines.launch

/**
 * La pantalla donde se juega una etapa (un juego en una dificultad). Es la misma para los 5 juegos:
 * pone el color, el título y la barra de progreso, y deja que cada Partida (PartidaPareja, PartidaTren…)
 * dibuje su juego en la zona del centro. Al terminar muestra el resultado, guarda las estrellas
 * en la base de datos y marca como aprendidas las señas que el niño acertó.
 */
class JuegoFragment : Fragment(), Anfitrion {

    private var _binding: FragmentJuegoBinding? = null
    private val binding get() = _binding!!
    private val sesionViewModel: SesionViewModel by activityViewModels()

    private var etapa: Etapa = Etapa.TODAS.first()
    private var partida: Partida? = null
    private val estrellas = HashMap<Etapa, Int>()
    private val aprendidasAntes = HashSet<String>()
    private val aprendidasEnEstaPartida = LinkedHashSet<String>()
    private var corredor = "🧒"

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentJuegoBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val argumentos = requireArguments()
        etapa = Etapa.de(argumentos.getInt("juegoId"), argumentos.getInt("dificultad"))

        binding.btnSalir.setOnClickListener { findNavController().popBackStack() }
        binding.btnMapa.setOnClickListener {
            // Si venimos del botón "Seguir jugando" de Inicio, el mapa todavía no está en la pila: lo abrimos
            val nav = findNavController()
            if (!nav.popBackStack(R.id.practicaFragment, false)) nav.navigate(R.id.practicaFragment)
        }
        binding.btnOtraVez.setOnClickListener { empezar(etapa) }
        binding.btnSiguiente.setOnClickListener {
            val siguiente = etapa.siguiente()
            if (siguiente != null) empezar(siguiente)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            for (fila in sesionViewModel.progresoJuegosAhora()) {
                val clave = runCatching { Etapa.de(fila.juegoId, fila.dificultad) }.getOrNull() ?: continue
                estrellas[clave] = fila.estrellas
            }
            aprendidasAntes.addAll(sesionViewModel.palabrasAprendidasAhora())
            val avatar = sesionViewModel.perfilActivo.value?.avatar
            if (avatar != null && !FotoPerfil.esFoto(avatar)) corredor = avatar
            if (_binding != null) empezar(etapa)
        }
    }

    // ── Empezar una etapa ───────────────────────────────────────────────────

    private fun empezar(nueva: Etapa) {
        partida?.liberar()
        partida = null
        etapa = nueva
        aprendidasEnEstaPartida.clear()

        val paleta = Estilo.paleta(nueva.juego)
        binding.raizJuego.background =
            GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(paleta.base, paleta.oscuro))
        binding.tituloJuego.text = "Nivel ${nueva.juego.id} · ${nueva.juego.titulo}"
        binding.chipDificultad.text = "${nueva.dificultad.emoji} ${nueva.dificultad.etiqueta}"
        binding.instruccion.text = nueva.juego.instruccion
        binding.panelResultado.visibility = View.GONE
        binding.zonaJuego.visibility = View.VISIBLE

        val config = Configuracion.de(nueva)
        construirSegmentos(config.rondas)

        val ctx = requireContext()
        val zona = binding.zonaJuego
        val nuevaPartida: Partida = when (nueva.juego) {
            Juego.PAREJA -> PartidaPareja(ctx, zona, this, GeneradorPreguntas.paraEtapa(nueva, aprendidasAntes))
            Juego.QUE_SENA -> PartidaQueSena(ctx, zona, this, GeneradorPreguntas.paraEtapa(nueva, aprendidasAntes))
            Juego.EMOCIONES -> PartidaEmociones(ctx, zona, this, GeneradorPreguntas.paraEtapa(nueva, aprendidasAntes))
            Juego.TREN -> PartidaTren(
                ctx, zona, this,
                GeneradorPreguntas.planTren(BancoPalabras.conImagen(nueva.dificultad), config.rondas, config.extras, aprendidasAntes)
            )
            Juego.CARRERA -> PartidaCarrera(
                ctx, zona, this,
                GeneradorPreguntas.paraEtapa(nueva, aprendidasAntes),
                config.msRivales,
                corredor,
                listOf("🐴", "🐵", "🐶", "🐱").filter { it != corredor }.take(config.msRivales.size)
            )
        }
        partida = nuevaPartida
        nuevaPartida.iniciar()
    }

    // ── Lo que le piden las partidas a esta pantalla ────────────────────────

    override fun progreso(hechas: Int, total: Int) {
        val b = _binding ?: return
        if (b.barraProgreso.childCount != total) construirSegmentos(total)
        for (i in 0 until b.barraProgreso.childCount) {
            val color = if (i < hechas) Estilo.BLANCO else Estilo.VELO
            b.barraProgreso.getChildAt(i).background = fondoRedondo(requireContext(), color, 5)
        }
    }

    override fun palabraAprendida(palabra: String) {
        aprendidasEnEstaPartida.add(palabra)
        sesionViewModel.marcarPalabraVista(palabra)
    }

    override fun terminar(resultado: Resultado) {
        if (_binding == null) return
        val ganadas = Puntuacion.estrellas(etapa.juego, resultado)
        val nuevas = aprendidasEnEstaPartida.count { it !in aprendidasAntes }
        aprendidasAntes.addAll(aprendidasEnEstaPartida)
        estrellas[etapa] = maxOf(estrellas[etapa] ?: 0, ganadas)
        sesionViewModel.guardarResultado(etapa.juego.id, etapa.dificultad.nivel, ganadas, Puntuacion.puntaje(resultado))

        // Un instante para ver cómo terminó la partida antes de mostrar el resultado
        binding.root.postDelayed({
            if (_binding != null) mostrarResultado(ganadas, nuevas, resultado)
        }, 350)
    }

    // ── Resultado ───────────────────────────────────────────────────────────

    private fun mostrarResultado(ganadas: Int, nuevas: Int, resultado: Resultado) {
        partida?.liberar()
        partida = null

        val b = binding
        b.emojiResultado.text = when (ganadas) {
            3 -> "🏆"
            2 -> "🥳"
            1 -> "😊"
            else -> "💪"
        }
        b.tituloResultado.text = when (ganadas) {
            3 -> "¡Perfecto!"
            2 -> "¡Muy bien!"
            1 -> "¡Lo lograste!"
            else -> "¡Casi!"
        }
        b.estrellasResultado.text = MapaJuegos.estrellasTexto(ganadas)
        b.textoResultado.text = when {
            ganadas == 0 -> "Los rivales llegaron primero esta vez.\n¡Inténtalo otra vez, tú puedes!"
            etapa.juego == Juego.CARRERA -> "¡Llegaste primero a la meta! 🏁"
            etapa.juego == Juego.TREN -> "¡El tren salió con todas sus palabras! 🚂"
            else -> "Acertaste ${Puntuacion.puntaje(resultado)} de ${resultado.total} a la primera"
        }
        b.textoNuevas.text = when (nuevas) {
            0 -> ""
            1 -> "✨ ¡Aprendiste 1 seña nueva!"
            else -> "✨ ¡Aprendiste $nuevas señas nuevas!"
        }

        val siguiente = etapa.siguiente()
        val puedeSeguir = ganadas > 0 && siguiente != null &&
            Desbloqueo.estaAbierta(siguiente) { estrellas[it] ?: 0 }
        b.btnSiguiente.visibility = if (puedeSeguir) View.VISIBLE else View.GONE

        b.zonaJuego.visibility = View.INVISIBLE
        b.panelResultado.visibility = View.VISIBLE
        rebotar(b.emojiResultado)
        if (ganadas > 0) {
            b.capaConfeti.post { lluviaDeConfeti(b.capaConfeti) }
        }
    }

    // ── Barra de progreso ───────────────────────────────────────────────────

    private fun construirSegmentos(total: Int) {
        val b = _binding ?: return
        val ctx = requireContext()
        b.barraProgreso.removeAllViews()
        for (i in 0 until total) {
            val segmento = View(ctx)
            segmento.background = fondoRedondo(ctx, Estilo.VELO, 5)
            val params = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            params.setMargins(ctx.dp(2), 0, ctx.dp(2), 0)
            b.barraProgreso.addView(segmento, params)
        }
    }

    // ── Ciclo de vida ───────────────────────────────────────────────────────

    override fun onPause() {
        super.onPause()
        partida?.pausar()
    }

    override fun onResume() {
        super.onResume()
        partida?.reanudar()
    }

    override fun onDestroyView() {
        partida?.liberar()
        partida = null
        super.onDestroyView()
        _binding = null
    }
}
