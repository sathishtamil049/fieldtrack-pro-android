package com.fieldtrackpro.app.data

import android.content.Context
import com.fieldtrackpro.app.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*
import java.util.concurrent.TimeUnit

interface FieldTrackApi {
    @POST("auth/login") suspend fun login(@Body req: LoginRequest): LoginResponse
    @GET("dashboard") suspend fun getDashboard(): DashboardResponse
    @GET("trips/active") suspend fun getActiveTrip(): TripResponse
    @POST("trips/start") suspend fun startTrip(@Body body: TripRequest): TripResponse
    @POST("trips/stop") suspend fun stopTrip(@Body body: TripRequest): TripResponse
    @POST("gps/update") suspend fun uploadGpsBatch(@Body body: GpsBatchPayload): GenericResponse
    @GET("gps/latest") suspend fun getLiveDevices(): LiveDevicesResponse

    @GET("staff") suspend fun getStaff(): StaffListResponse
    @POST("staff") suspend fun createStaff(@Body body: CreateStaffRequest): GenericResponse

    @GET("stores") suspend fun getStores(): StoresResponse
    @POST("stores") suspend fun createStore(@Body body: CreateStoreRequest): GenericResponse

    @GET("products") suspend fun getProducts(): ProductsResponse
    @POST("products") suspend fun createProduct(@Body body: CreateProductRequest): GenericResponse

    @GET("petrol") suspend fun getPetrol(): PetrolResponse
    @POST("petrol/{id}/decide") suspend fun decidePetrol(@Path("id") id: Int, @Body body: ExpenseDecisionRequest): GenericResponse

    @GET("attendance") suspend fun getAttendance(): AttendanceResponse
    @POST("attendance/checkin") suspend fun checkIn(@Body body: GpsOnlyRequest): GenericResponse
    @POST("attendance/checkout") suspend fun checkOut(@Body body: GpsOnlyRequest): GenericResponse

    @GET("expenses") suspend fun getExpenses(): ExpensesResponse
    @POST("expenses") suspend fun createExpense(@Body body: CreateExpenseRequest): GenericResponse
    @POST("expenses/{id}/decide") suspend fun decideExpense(@Path("id") id: Int, @Body body: ExpenseDecisionRequest): GenericResponse

    @GET("reports/{key}") suspend fun getReport(@Path("key") key: String): ReportResponse
    @GET("targets") suspend fun getTargets(): TargetsResponse
    @GET("settings") suspend fun getSettings(): SettingsResponse
    @POST("settings") suspend fun updateSettings(@Body body: SettingsUpdateRequest): GenericResponse

    @POST("visits/start") suspend fun startVisit(@Body body: StartVisitRequest): StartVisitResponse
    @Multipart
    @POST("visits/complete")
    suspend fun completeVisit(
        @Part("visit_id") visitId: RequestBody, @Part("customer_name") customerName: RequestBody,
        @Part("person_met") personMet: RequestBody, @Part("purpose") purpose: RequestBody,
        @Part("order_qty") orderQty: RequestBody, @Part("order_unit") orderUnit: RequestBody,
        @Part("potential_qty") potentialQty: RequestBody, @Part("potential_unit") potentialUnit: RequestBody,
        @Part("remarks") remarks: RequestBody, @Part("next_followup_date") nextFollowupDate: RequestBody,
        @Part("latitude") latitude: RequestBody, @Part("longitude") longitude: RequestBody
    ): GenericResponse
}

object ApiClient {
    fun create(context: Context): FieldTrackApi {
        val prefs = context.getSharedPreferences("ftp_auth", Context.MODE_PRIVATE)
        val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val token = prefs.getString("token", null)
                val req = chain.request().newBuilder().apply {
                    if (!token.isNullOrBlank()) addHeader("Authorization", "Bearer $token")
                }.build()
                chain.proceed(req)
            }
            .build()

        return Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(FieldTrackApi::class.java)
    }
}
