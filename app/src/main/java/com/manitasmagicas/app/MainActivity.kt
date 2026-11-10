package com.manitasmagicas.app

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import com.manitasmagicas.app.databinding.ActivityMainBinding

/**
 * Actividad única de la app. Todas las pantallas son Fragments manejados
 * por el Navigation Component (ver res/navigation/nav_graph.xml).
 *
 * La barra inferior es una vista propia (no BottomNavigationView) para tener
 * control total del estilo — se muestra u oculta según en qué pantalla estemos.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController

    // Pantallas donde SÍ se muestra la barra inferior (los juegos van a pantalla completa, sin barra)
    private val tabsPrincipales = setOf(
        R.id.inicioFragment,
        R.id.diccionarioSubcatsFragment,
        R.id.diccionarioPalabrasFragment,
        R.id.diccionarioDetalleFragment,
        R.id.practicaFragment,
        R.id.vozFragment,
        R.id.gestoFragment
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        navController = navHostFragment.navController

        configurarBarraInferior()
        configurarBotonAtras()

        navController.addOnDestinationChangedListener { _, destination, _ ->
            val mostrar = tabsPrincipales.contains(destination.id)
            binding.bottomNav.visibility = if (mostrar) android.view.View.VISIBLE else android.view.View.GONE
            actualizarSeleccionTab(destination.id)
        }
    }

    /**
     * El botón "← Atrás" (id btn_atras) está en casi todas las pantallas. Si la pantalla le puso su propia
     * acción (por ejemplo Diccionario o el Registro, que vuelven a la pantalla anterior) se respeta; si no
     * (Práctica, Voz, Seña a texto, la lista de temas), vuelve a Inicio.
     * Así cualquier pantalla nueva con un botón btn_atras ya funciona sin escribir nada más.
     */
    private fun configurarBotonAtras() {
        supportFragmentManager.registerFragmentLifecycleCallbacks(
            object : FragmentManager.FragmentLifecycleCallbacks() {
                override fun onFragmentViewCreated(fm: FragmentManager, f: Fragment, v: View, savedInstanceState: Bundle?) {
                    val atras = v.findViewById<View>(R.id.btn_atras) ?: return
                    if (atras.hasOnClickListeners()) return
                    atras.setOnClickListener {
                        if (!navController.popBackStack(R.id.inicioFragment, false)) {
                            navController.navigate(R.id.inicioFragment)
                        }
                    }
                }
            },
            true   // también en las pantallas que cuelgan del NavHostFragment
        )
    }

    private fun configurarBarraInferior() {
        binding.tabInicio.setOnClickListener { irATab(R.id.inicioFragment) }
        binding.tabDiccionario.setOnClickListener { irATab(R.id.diccionarioSubcatsFragment) }
        binding.tabPractica.setOnClickListener { irATab(R.id.practicaFragment) }
        binding.tabVoz.setOnClickListener { irATab(R.id.vozFragment) }
        binding.tabGesto.setOnClickListener { irATab(R.id.gestoFragment) }
    }

    private fun irATab(destinoId: Int) {
        if (navController.currentDestination?.id == destinoId) return

        if (destinoId == R.id.inicioFragment) {
            // Volver a Inicio: sube por la pila hasta llegar ahí, sin importar qué tan profundo estemos
            // (por ejemplo, dentro de Diccionario -> Palabras -> Detalle).
            navController.popBackStack(R.id.inicioFragment, false)
        } else {
            // Ir a cualquier otra pestaña: primero nos aseguramos de estar en Inicio (para no acumular
            // historial de pestañas anteriores), y desde ahí navegamos a la pestaña elegida.
            if (navController.currentDestination?.id != R.id.inicioFragment) {
                navController.popBackStack(R.id.inicioFragment, false)
            }
            navController.navigate(destinoId)
        }
    }

    private fun actualizarSeleccionTab(destinoId: Int) {
        val activo = ContextCompat.getColor(this, R.color.violet)
        val inactivo = ContextCompat.getColor(this, R.color.ink_soft)

        // El diccionario cuenta como "activo" también cuando estamos viendo palabras o detalle
        val diccionarioActivo = destinoId == R.id.diccionarioSubcatsFragment ||
            destinoId == R.id.diccionarioPalabrasFragment ||
            destinoId == R.id.diccionarioDetalleFragment
        val practicaActiva = destinoId == R.id.practicaFragment || destinoId == R.id.juegoFragment

        binding.tabInicioLabel.setTextColor(if (destinoId == R.id.inicioFragment) activo else inactivo)
        binding.tabDiccionarioLabel.setTextColor(if (diccionarioActivo) activo else inactivo)
        binding.tabPracticaLabel.setTextColor(if (practicaActiva) activo else inactivo)
        binding.tabVozLabel.setTextColor(if (destinoId == R.id.vozFragment) activo else inactivo)
        binding.tabGestoLabel.setTextColor(if (destinoId == R.id.gestoFragment) activo else inactivo)
    }

    override fun onSupportNavigateUp(): Boolean {
        return navController.navigateUp() || super.onSupportNavigateUp()
    }
}
