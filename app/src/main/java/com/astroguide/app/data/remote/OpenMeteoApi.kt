package com.astroguide.app.data.remote

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

data class OpenMeteoResponse(val hourly: HourlyWeather? = null)
data class HourlyWeather(
    val time: List<String> = emptyList(),
    val cloud_cover: List<Int> = emptyList(),
    val relative_humidity_2m: List<Int> = emptyList(),
    val wind_speed_10m: List<Double> = emptyList(),
    val precipitation_probability: List<Int> = emptyList(),
    val temperature_2m: List<Double> = emptyList(),
    val weather_code: List<Int> = emptyList()
)

interface OpenMeteoApi {
    @GET("v1/forecast")
    suspend fun forecast(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("hourly") hourly: String = "cloud_cover,relative_humidity_2m,wind_speed_10m,precipitation_probability,temperature_2m,weather_code",
        @Query("forecast_days") forecastDays: Int = 2,
        @Query("timezone") timezone: String = "auto"
    ): OpenMeteoResponse

    companion object {
        fun create(): OpenMeteoApi = Retrofit.Builder()
            .baseUrl("https://api.open-meteo.com/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(OpenMeteoApi::class.java)
    }
}