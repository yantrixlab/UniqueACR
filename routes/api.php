<?php

use App\Http\Controllers\Api\Admin\AdminAuthController;
use App\Http\Controllers\Api\Admin\AdminEnquiryController;
use App\Http\Controllers\Api\Admin\AdminEnquiryTrashController;
use App\Http\Controllers\Api\Admin\AdminServiceTypeController;
use App\Http\Controllers\Api\BlogPostController;
use App\Http\Controllers\Api\EnquiryController;
use App\Http\Controllers\Api\LeadController;
use App\Http\Controllers\Api\ProductController;
use App\Http\Controllers\Api\ServiceController;
use Illuminate\Support\Facades\Route;

Route::get('/services', [ServiceController::class, 'index']);
Route::get('/products', [ProductController::class, 'index']);
Route::get('/posts', [BlogPostController::class, 'index']);
Route::post('/enquiries', [EnquiryController::class, 'store'])->middleware('throttle:20,1');
Route::post('/leads', [LeadController::class, 'store'])->middleware('throttle:20,1');

Route::prefix('admin')->group(function () {
    Route::post('/login', [AdminAuthController::class, 'login'])->middleware('throttle:10,1');

    Route::middleware(['auth:sanctum', 'admin.role'])->group(function () {
        Route::post('/logout', [AdminAuthController::class, 'logout']);
        Route::get('/me', [AdminAuthController::class, 'me']);
        Route::get('/enquiries', [AdminEnquiryController::class, 'index']);
        Route::get('/enquiries/stats', [AdminEnquiryController::class, 'stats']);
        Route::get('/enquiries/{enquiry}', [AdminEnquiryController::class, 'show']);
        Route::patch('/enquiries/{enquiry}', [AdminEnquiryController::class, 'update']);
        Route::delete('/enquiries/{enquiry}', [AdminEnquiryController::class, 'destroy']);
        Route::post('/enquiries/{id}/restore', [AdminEnquiryController::class, 'restore'])->whereNumber('id');
        Route::get('/service-types', [AdminServiceTypeController::class, 'index']);

        Route::middleware('super_admin.role')->group(function () {
            Route::post('/enquiries/clear', [AdminEnquiryTrashController::class, 'clear']);
            Route::post('/enquiries/restore-batch', [AdminEnquiryTrashController::class, 'restoreBatch']);
            Route::get('/trash/enquiries', [AdminEnquiryTrashController::class, 'index']);
            Route::post('/trash/restore', [AdminEnquiryTrashController::class, 'restoreMany']);
            Route::delete('/trash', [AdminEnquiryTrashController::class, 'destroyMany']);
        });
    });
});
