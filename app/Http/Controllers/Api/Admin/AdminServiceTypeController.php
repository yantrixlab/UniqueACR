<?php

namespace App\Http\Controllers\Api\Admin;

use App\Http\Controllers\Controller;
use App\Models\Enquiry;
use App\Support\ServiceTypes;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;

class AdminServiceTypeController extends Controller
{
    /**
     * `booking_types` (for alert-sound settings) goes to every admin user. The per-type counts used
     * by the "clear enquiries" screen are only sent to super admins.
     */
    public function index(Request $request): JsonResponse
    {
        $data = ['booking_types' => ServiceTypes::BOOKING];

        if ($request->user()->isSuperAdmin()) {
            $counts = Enquiry::query()
                ->selectRaw('service_type, count(*) as total')
                ->groupBy('service_type')
                ->pluck('total', 'service_type');

            // PHP stores a NULL group key as '' so this single lookup covers both NULL and empty.
            $none = (int) ($counts[''] ?? 0);

            $breakdown = $counts
                ->reject(fn ($total, $type) => $type === '')
                ->map(fn ($total, $type) => ['value' => (string) $type, 'label' => (string) $type, 'count' => (int) $total])
                ->sortByDesc('count')
                ->values();

            if ($none > 0) {
                $breakdown->push(['value' => ServiceTypes::NONE, 'label' => 'No service type', 'count' => $none]);
            }

            $data['breakdown'] = $breakdown->all();
            $data['total'] = (int) $counts->sum();
        }

        return response()->json(['data' => $data]);
    }
}
