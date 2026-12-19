package com.uniqueacr.admin.network;

import com.uniqueacr.admin.model.AdminProfile;
import com.uniqueacr.admin.model.Enquiry;
import com.uniqueacr.admin.model.EnquiryStats;
import com.uniqueacr.admin.model.LoginRequest;
import com.uniqueacr.admin.model.LoginResponse;
import com.uniqueacr.admin.model.PaginatedResponse;
import com.uniqueacr.admin.model.ServiceTypes;
import com.uniqueacr.admin.model.StatusUpdateRequest;

import com.google.gson.annotations.SerializedName;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.HTTP;
import retrofit2.http.PATCH;
import retrofit2.http.POST;
import retrofit2.http.Path;
import retrofit2.http.Query;

public interface ApiService {

    @POST("admin/login")
    Call<LoginResponse> login(@Body LoginRequest request);

    @GET("admin/me")
    Call<MeResponse> getMe();

    @POST("admin/logout")
    Call<Void> logout();

    /** @param type "booking" for service bookings, "other" for everything else. */
    @GET("admin/enquiries")
    Call<PaginatedResponse<Enquiry>> getEnquiries(@Query("page") int page, @Query("type") String type);

    @GET("admin/enquiries/stats")
    Call<EnquiryStatsResponse> getEnquiryStats();

    @GET("admin/enquiries/{id}")
    Call<EnquiryResponse> getEnquiry(@Path("id") long id);

    @PATCH("admin/enquiries/{id}")
    Call<EnquiryResponse> updateEnquiryStatus(@Path("id") long id, @Body StatusUpdateRequest request);

    @DELETE("admin/enquiries/{id}")
    Call<Void> deleteEnquiry(@Path("id") long id);

    @POST("admin/enquiries/{id}/restore")
    Call<EnquiryResponse> restoreEnquiry(@Path("id") long id);

    @GET("admin/service-types")
    Call<ServiceTypesResponse> getServiceTypes();

    // Super admin only.
    @GET("admin/trash/enquiries")
    Call<PaginatedResponse<Enquiry>> getTrash(@Query("page") int page);

    @POST("admin/trash/restore")
    Call<Void> restoreFromTrash(@Body IdsRequest request);

    @HTTP(method = "DELETE", path = "admin/trash", hasBody = true)
    Call<Void> deleteFromTrash(@Body TrashDeleteRequest request);

    @POST("admin/enquiries/clear")
    Call<ClearResponse> clearEnquiries(@Body ClearRequest request);

    @POST("admin/enquiries/restore-batch")
    Call<Void> restoreBatch(@Body BatchRequest request);

    class IdsRequest {
        private final List<Long> ids;

        public IdsRequest(List<Long> ids) {
            this.ids = ids;
        }
    }

    /** Either a list of ids or all = true (empty the trash). Null fields are not sent. */
    class TrashDeleteRequest {
        private final Boolean all;
        private final List<Long> ids;

        public TrashDeleteRequest(Boolean all, List<Long> ids) {
            this.all = all;
            this.ids = ids;
        }
    }

    class ClearRequest {
        private final Boolean all;

        @SerializedName("service_types")
        private final List<String> serviceTypes;

        public ClearRequest(Boolean all, List<String> serviceTypes) {
            this.all = all;
            this.serviceTypes = serviceTypes;
        }
    }

    class BatchRequest {
        private final String batch;

        public BatchRequest(String batch) {
            this.batch = batch;
        }
    }

    class ClearResponse {
        private ClearResult data;

        public ClearResult getData() {
            return data;
        }
    }

    class ClearResult {
        private int cleared;
        private String batch;

        public int getCleared() {
            return cleared;
        }

        public String getBatch() {
            return batch;
        }
    }

    class ServiceTypesResponse {
        private ServiceTypes data;

        public ServiceTypes getData() {
            return data;
        }
    }

    class MeResponse {
        private AdminProfile data;

        public AdminProfile getData() {
            return data;
        }
    }

    class EnquiryStatsResponse {
        private EnquiryStats data;

        public EnquiryStats getData() {
            return data;
        }
    }

    class EnquiryResponse {
        private Enquiry data;

        public Enquiry getData() {
            return data;
        }
    }
}
