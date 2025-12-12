package com.example.ciclovidaactivity

import android.util.Log
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class PokemonViewModel : ViewModel() {
    private val BASE_URL = "https://pokeapi.co/api/v2/"

    // 1. Inicialización de Retrofit
    private val retrofit = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
    private val apiService: PokeApiService = retrofit.create(PokeApiService::class.java)

    // 2. LiveData (Datos observables)
    val pokemonList = MutableLiveData<List<PokemonRef>>()
    val selectedPokemon = MutableLiveData<PokemonDetail?>()
    val isLoading = MutableLiveData<Boolean>()
    val error = MutableLiveData<String?>()

    init {
        fetchPokemonList()
    }

    // Función para obtener la lista inicial de Pokémon y sus descripciones
    private fun fetchPokemonList() {
        isLoading.value = true
        error.value = null

        viewModelScope.launch {
            try {
                // 1. Obtenemos la lista inicial de referencias
                val response = apiService.getPokemonList()
                val pokemonRefs = response.results

                // 2. Lanzamos todas las llamadas para las descripciones en paralelo
                val updatedPokemonRefs = coroutineScope {
                    pokemonRefs.map { pokemon ->
                        async { // `async` inicia una tarea concurrente y devuelve un `Deferred`
                            pokemon.getId()?.let { id ->
                                try {
                                    val species = apiService.getPokemonSpecies(id)
                                    val description = species.flavorTextEntries
                                        .find { it.language.name == "es" }?.flavorText
                                        ?: species.flavorTextEntries
                                            .find { it.language.name == "en" }?.flavorText

                                    pokemon.description = description?.replace('\n', ' ')
                                } catch (e: Exception) {
                                    Log.e("PokemonViewModel", "Error fetching description for ID $id", e)
                                    pokemon.description = "Descripción no disponible."
                                }
                            }
                            pokemon // Devolvemos el pokémon (modificado o no)
                        }
                    }.awaitAll() // 3. Esperamos a que todas las tareas `async` terminen
                }

                pokemonList.value = updatedPokemonRefs // 4. Actualizamos LiveData una sola vez

            } catch (e: Exception) {
                Log.e("PokeViewModel", "Error al obtener lista: ${e.message}", e)
                error.value = "Error al cargar la lista de Pokémon: ${e.message}"
            } finally {
                isLoading.value = false
            }
        }
    }

    // Función para obtener el detalle de un Pokémon al hacer clic
    fun selectPokemon(pokemonRef: PokemonRef) {
        val id = pokemonRef.getId()
        if (id == null) {
            error.value = "ID de Pokémon no válido."
            return
        }

        isLoading.value = true
        error.value = null
        selectedPokemon.value = null // Limpiar el detalle anterior

        viewModelScope.launch {
            try {
                val detail = apiService.getPokemonDetail(id)
                selectedPokemon.value = detail
            } catch (e: Exception) {
                Log.e("PokeViewModel", "Error al obtener detalle: ${e.message}")
                error.value = "Error al cargar el detalle de ${pokemonRef.name}: ${e.message}"
            } finally {
                isLoading.value = false
            }
        }
    }

    // Función para volver a la lista (limpiar el detalle)
    fun clearSelection() {
        selectedPokemon.value = null
    }
}