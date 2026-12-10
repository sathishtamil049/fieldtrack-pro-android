package com.fieldtrackpro.app.data

data class LoginRequest(val email: String, val password: String, val device_uid: String)
data class UserDto(val id: Int, val name: String, val email: String, val role: String)
data class LoginResponse(val status: String, val token: String?, val user: UserDto?, val message: String?)

data class TripRequest(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val device_uid: String? = null,
    val device_name: String? = "Android Native"
)
data class TripDto(val id: Int, val started_at: String?, val status: String?, val total_distance_km: String?)
data class TripResponse(val status: String, val trip: TripDto? = null, val total_distance_km: Double? = null, val message: String? = null)

data class GpsOnlyRequest(val latitude: Double? = null, val longitude: Double? = null)
data class StartVisitRequest(val store_id: Int, val latitude: Double? = null, val longitude: Double? = null, val accuracy: Float? = null)
data class StartVisitResponse(val status: String, val visit_id: Int? = null, val distance_m: Double? = null, val message: String? = null)

data class CreateExpenseRequest(val expense_date: String, val expense_type: String, val amount: String, val description: String)
data class GpsPointPayload(val latitude: Double, val longitude: Double, val accuracy: Float?, val speed: Float?, val heading: Float?, val recorded_at: String)
data class GpsBatchPayload(val points: List<GpsPointPayload>)
data class GenericResponse(val status: String, val message: String? = null, val inserted: Int? = null, val id: Int? = null, val expense_id: Int? = null)

data class DashboardKpis(
    val staff_count: Int? = null, val team_count: Int? = null,
    val online_devices: Int? = null, val assigned_stores: Int? = null,
    val today_visits: Int? = null, val pending_expenses: Int? = null
)
data class DashboardResponse(val status: String, val role: String? = null, val active_trip: TripDto? = null, val kpis: DashboardKpis? = null)

data class StaffDto(val id: Int, val name: String, val email: String, val role: String, val status: Int, val phone: String?, val vehicle_number: String?, val petrol_rate_per_km: String?)
data class StaffListResponse(val status: String, val staff: List<StaffDto> = emptyList())
data class CreateStaffRequest(val name: String, val email: String, val password: String, val role: String, val phone: String = "", val vehicle_number: String = "")

data class StoreDto(val id: Int, val store_code: String?, val store_name: String, val owner_name: String?, val mobile: String?, val village: String?, val district: String?, val latitude: Double?, val longitude: Double?, val visit_radius_m: Int?, val status: String?)
data class StoresResponse(val status: String, val stores: List<StoreDto> = emptyList())
data class CreateStoreRequest(val store_code: String, val store_name: String, val owner_name: String, val mobile: String, val village: String, val district: String, val visit_radius_m: Int = 300)

data class ProductDto(val id: Int, val product_code: String, val product_name: String, val category: String?, val unit: String, val price: String, val status: String)
data class ProductsResponse(val status: String, val products: List<ProductDto> = emptyList())
data class CreateProductRequest(val product_code: String, val product_name: String, val unit: String, val price: String, val category: String = "Milk")

data class PetrolDto(val id: Int, val staff_name: String?, val claim_date: String, val eligible_distance_km: String?, val calculated_amount: String?, val claimed_amount: String?, val status: String?)
data class PetrolResponse(val status: String, val claims: List<PetrolDto> = emptyList())

data class AttendanceDto(val id: Int, val staff_name: String?, val work_date: String, val check_in: String?, val check_out: String?, val status: String)
data class AttendanceResponse(val status: String, val records: List<AttendanceDto> = emptyList())

data class TargetDto(val id: Int, val staff_name: String?, val target_month: String, val target_visits: Int, val target_order_qty: String, val incentive_note: String?)
data class TargetsResponse(val status: String, val targets: List<TargetDto> = emptyList())

data class ReportResponse(val status: String, val title: String?, val headers: List<String> = emptyList(), val rows: List<List<String>> = emptyList())

data class SettingsResponse(val status: String, val settings: Map<String, String> = emptyMap())
data class SettingsUpdateRequest(val company_name: String, val map_provider: String, val gps_interval_seconds: String, val store_visit_radius_m: String, val petrol_rate_per_km: String)

data class LiveDeviceDto(val id: Int, val name: String, val role: String, val device_name: String?, val last_latitude: Double, val last_longitude: Double, val last_seen: String?, val tracking_status: String)
data class LiveDevicesResponse(val status: String, val devices: List<LiveDeviceDto> = emptyList())

data class ExpenseDto(val id: Int, val staff_name: String?, val expense_date: String, val expense_type: String, val amount: String, val description: String?, val status: String)
data class ExpensesResponse(val status: String, val expenses: List<ExpenseDto> = emptyList())
data class ExpenseDecisionRequest(val decision: String, val remarks: String = "")
