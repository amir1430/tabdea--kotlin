package com.example.myapplication

import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.DecimalFormat
import kotlin.properties.ReadOnlyProperty

private val PRICE_FORMAT = ThreadLocal.withInitial { DecimalFormat("0.00") }
private fun fmt2(d: Double): String = PRICE_FORMAT.get().format(d)

data class MarketPrice(
    val high24: String,
    val low24: String,
    val price: String,
    val changePercent24: String,
) {
    companion object {
        fun fromJson(json: JSONObject): MarketPrice {
            return MarketPrice(
                high24 = json.getString("high_24"),
                low24 = json.getString("low_24"),
                price = json.getString("price"),
                changePercent24 = json.getString("change_percent_24"),
            )
        }
    }
}

data class CurrencyData(
    val markets: Map<String, MarketPrice>,
) {
    companion object {
        fun fromJson(json: JSONObject): CurrencyData {
            val markets = mutableMapOf<String, MarketPrice>()
            json.keys().forEach { key ->
                markets[key] = MarketPrice.fromJson(json.getJSONObject(key))
            }
            return CurrencyData(markets = markets)
        }

        fun fromJsonMap(json: JSONObject): Map<String, CurrencyData> {
            val result = mutableMapOf<String, CurrencyData>()
            json.keys().forEach { key ->
                result[key] = fromJson(json.getJSONObject(key))
            }
            return result
        }
    }
}

data class StaticMarket(
    val id: Int,
    val representationName: String,
    val volume: String,
    val usdtVolume: String,
) {
    companion object {
        fun fromJson(json: JSONObject): StaticMarket {
            return StaticMarket(
                id = json.getInt("id"),
                representationName = json.getString("representation_name"),
                volume = json.getString("volume"),
                usdtVolume = json.getString("usdt_volume"),
            )
        }
    }
}

data class CurrencyStatic(
    val id: Int,
    val genre: String,
    val created: String,
    val representationName: String,
    val name: String,
    val volume: String,
    val usdtVolume: String,
    val markets: Map<String, StaticMarket>,
) {
    companion object {
        fun fromJson(json: JSONObject): CurrencyStatic {
            val marketsJson = json.getJSONObject("markets")
            val markets = mutableMapOf<String, StaticMarket>()
            marketsJson.keys().forEach { key ->
                markets[key] = StaticMarket.fromJson(marketsJson.getJSONObject(key))
            }
            return CurrencyStatic(
                id = json.getInt("id"),
                genre = json.getString("genre"),
                created = json.getString("created"),
                representationName = json.getString("representation_name"),
                name = json.getString("name"),
                volume = json.getString("volume"),
                usdtVolume = json.getString("usdt_volume"),
                markets = markets,
            )
        }

        fun fromJsonMap(json: JSONObject): Map<String, CurrencyStatic> {
            val result = mutableMapOf<String, CurrencyStatic>()
            json.keys().forEach { key ->
                result[key] = fromJson(json.getJSONObject(key))
            }
            return result
        }
    }
}

class ApiService {
    companion object {
        const val BASE_URL = "https://api-web.tabdeal.org"
    }

    private fun get(path: String): String {
        val url = URL("$BASE_URL$path")
        val connection = url.openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        return connection.inputStream.bufferedReader().use { it.readText() }
    }

    suspend fun getCurrenciesDynamicInfo(): Map<String, CurrencyData> {
        return withContext(Dispatchers.IO) {
            val responseBody = get("/r/plots/currencies/dynamic-info/")
            val json = JSONObject(responseBody)
            val currencies = json.getJSONObject("currencies")
            CurrencyData.fromJsonMap(currencies)
        }
    }

    suspend fun getCurrenciesStatic(): Map<String, CurrencyStatic> {
        return withContext(Dispatchers.IO) {
            val responseBody = get("/r/treasury/currencies/static/")
            val json = JSONObject(responseBody)
            CurrencyStatic.fromJsonMap(json)
        }
    }
}

data class CurrencyInfo(
    val id: Int,
    val symbol: String,
    val representationName: String,
    val usdtVolume: Double,
    val changePercent: Double,
    val usdtPriceText: String,
    val irtPriceText: String,
    val changePercentText: String,
    val changeColor: Int?,
    val iconUrl: String,
) {
    companion object {
        fun merge(
            statics: Map<String, CurrencyStatic>,
            dynamics: Map<String, CurrencyData>?,
        ): Map<String, CurrencyInfo> {
            return statics.map { (symbol, static_) ->
                val dynamic_ = dynamics?.get(symbol)

                val usdtMarket = dynamic_?.markets?.get("USDT")
                val irtMarket = dynamic_?.markets?.get("IRT")

                val usdtPrice = usdtMarket?.price?.toDoubleOrNull() ?: 0.0
                val irtPrice = irtMarket?.price?.toDoubleOrNull() ?: 0.0
                val changePercent = usdtMarket?.changePercent24?.toDoubleOrNull() ?: 0.0

                val changeColor = when {
                    changePercent > 0 -> Color.GREEN
                    changePercent < 0 -> Color.RED
                    else -> null
                }

                symbol to CurrencyInfo(
                    id = static_.id,
                    symbol = symbol,
                    representationName = static_.representationName,
                    usdtVolume = static_.usdtVolume.toDoubleOrNull() ?: 0.0,
                    changePercent = changePercent,
                    usdtPriceText = fmt2(usdtPrice),
                    irtPriceText = fmt2(irtPrice),
                    changePercentText = fmt2(changePercent),
                    changeColor = changeColor,
                    iconUrl = "https://cdn.tabdeal.org/coin-icons/png/$symbol-icon-48.png",
                )
            }.toMap()
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CurrencyInfo) return false
        return id == other.id &&
                symbol == other.symbol &&
                usdtPriceText == other.usdtPriceText &&
                irtPriceText == other.irtPriceText &&
                changePercent == other.changePercent
    }

    override fun hashCode(): Int {
        var result = id
        result = 31 * result + symbol.hashCode()
        result = 31 * result + usdtPriceText.hashCode()
        result = 31 * result + irtPriceText.hashCode()
        result = 31 * result + changePercent.hashCode()
        return result
    }
}

sealed class UiState<out T> {
    data object Loading : UiState<Nothing>()
    data class Success<T>(val data: T) : UiState<T>()
    data class Error(val message: String) : UiState<Nothing>()
}

class CurrencyViewModel : ViewModel() {
    private val apiService = ApiService()

    private val _currencies = MutableLiveData<UiState<List<CurrencyInfo>>>(UiState.Loading)
    val currencies: LiveData<UiState<List<CurrencyInfo>>> = _currencies

    private var simulationJob: Job? = null

    fun loadCurrencies() {
        simulationJob?.cancel()
        _currencies.value = UiState.Loading
        viewModelScope.launch {
            try {
                val staticsDeferred = async { apiService.getCurrenciesStatic() }
                val dynamicsDeferred = async { apiService.getCurrenciesDynamicInfo() }

                val statics = staticsDeferred.await()
                val dynamics = dynamicsDeferred.await()

                val merged = withContext(Dispatchers.Default) {
                    CurrencyInfo.merge(statics, dynamics)
                        .values
                        .sortedByDescending { it.usdtVolume }
                }

                _currencies.value = UiState.Success(merged)
                startSimulation()
            } catch (e: Exception) {
                _currencies.value = UiState.Error(e.message ?: "Unknown error")
            }
        }
    }

    private fun startSimulation() {
        simulationJob?.cancel()
        simulationJob = viewModelScope.launch {
            while (isActive) {
                delay(500)
                val current = (_currencies.value as? UiState.Success)?.data ?: continue
                val updated = withContext(Dispatchers.Default) {
                    val size = current.size
                    val target = (size * 0.25).toInt()
                    val jitterIndices = HashSet<Int>(target * 2)
                    while (jitterIndices.size < target) {
                        jitterIndices.add(Random.nextInt(size))
                    }
                    current.mapIndexed { i, info ->
                        if (i in jitterIndices) jitter(info) else info
                    }.sortedByDescending { it.usdtVolume }
                }
                _currencies.value = UiState.Success(updated)
            }
        }
    }

    private fun jitter(info: CurrencyInfo): CurrencyInfo {
        fun factor() = 1.0 + Random.nextDouble(-0.10, 0.10)
        val newUsdtPrice = (info.usdtPriceText.toDoubleOrNull() ?: 0.0) * factor()
        val newIrtPrice = (info.irtPriceText.toDoubleOrNull() ?: 0.0) * factor()
        val newVolume = info.usdtVolume * factor()
        val newChangePercent = info.changePercent * factor()
        val newColor = when {
            newChangePercent > 0 -> Color.GREEN
            newChangePercent < 0 -> Color.RED
            else -> null
        }
        return info.copy(
            usdtVolume = newVolume,
            changePercent = newChangePercent,
            usdtPriceText = fmt2(newUsdtPrice),
            irtPriceText = fmt2(newIrtPrice),
            changePercentText = fmt2(newChangePercent),
            changeColor = newColor,
        )
    }

    override fun onCleared() {
        super.onCleared()
        simulationJob?.cancel()
    }
}

class MainActivity : AppCompatActivity() {
    private val vm: CurrencyViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val recycler = findViewById<RecyclerView>(R.id.currenciesRecyclerView)
        val progress = findViewById<ProgressBar>(R.id.loadingProgress)
        val errorText = findViewById<TextView>(R.id.errorText)

        val adapter = CurrencyAdapter()

        recycler.layoutManager = LinearLayoutManager(this)
        recycler.adapter = adapter
//        recycler.itemAnimator = null
        vm.currencies.observe(this, Observer { state ->
            when (state) {
                is UiState.Loading -> {
                    progress.visibility = View.VISIBLE
                    errorText.visibility = View.GONE
                    recycler.visibility = View.GONE
                }
                is UiState.Success -> {
                    progress.visibility = View.GONE
                    errorText.visibility = View.GONE
                    recycler.visibility = View.VISIBLE
                    adapter.submitList(state.data)
                }
                is UiState.Error -> {
                    progress.visibility = View.GONE
                    recycler.visibility = View.GONE
                    errorText.visibility = View.VISIBLE
                    errorText.text = state.message
                }
            }
        })

        vm.loadCurrencies()
    }
}