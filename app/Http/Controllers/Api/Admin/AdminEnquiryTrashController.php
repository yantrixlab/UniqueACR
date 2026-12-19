<?php

namespace App\Http\Controllers\Api\Admin;

use App\Http\Controllers\Controller;
use App\Models\Enquiry;
use App\Models\EnquiryView;
use App\Support\ServiceTypes;
use Illuminate\Database\Eloquent\Builder;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Str;

/** Trash and bulk clearing. Routes using this controller are super-admin only. */
class AdminEnquiryTrashController extends Controller
{
    public function index(Request $request): JsonResponse
    {
        $page = Enquiry::onlyTrashed()
            ->with(['deleter:id,name,email', 'requestedServiceRecord'])
            ->orderByDesc('deleted_at')
            ->paginate($request->integer('per_page', 20));

        $page->through(fn (Enquiry $enquiry) => array_merge($enquiry->toArray(), [
            'deleted_by_email' => $enquiry->deleter?->email,
            'deleted_by_name' => $enquiry->deleter?->name,
        ]));

        return response()->json($page);
    }

    public function restoreMany(Request $request): JsonResponse
    {
        $data = $request->validate([
            'ids' => ['required', 'array', 'min:1'],
            'ids.*' => ['integer'],
        ]);

        $restored = Enquiry::onlyTrashed()->whereIn('id', $data['ids'])->update($this->restoredColumns());

        return response()->json(['message' => 'Restored', 'restored' => $restored]);
    }

    /** Permanently deletes the given trashed enquiries, or everything in the trash when `all` is true. */
    public function destroyMany(Request $request): JsonResponse
    {
        $data = $request->validate([
            'all' => ['sometimes', 'boolean'],
            'ids' => ['required_without:all', 'array'],
            'ids.*' => ['integer'],
        ]);

        $query = Enquiry::onlyTrashed()
            ->when(! ($data['all'] ?? false), fn (Builder $q) => $q->whereIn('id', $data['ids'] ?? []));

        $ids = (clone $query)->pluck('id');
        EnquiryView::query()->whereIn('enquiry_id', $ids)->delete();
        $deleted = $query->forceDelete();

        return response()->json(['message' => 'Deleted permanently', 'deleted' => $deleted]);
    }

    /**
     * Moves every enquiry matching the chosen service types (or all of them) to the trash in one
     * batch, so the whole clear can be undone with restore-batch.
     */
    public function clear(Request $request): JsonResponse
    {
        $data = $request->validate([
            'all' => ['sometimes', 'boolean'],
            'service_types' => ['sometimes', 'array'],
            'service_types.*' => ['string', 'max:80'],
        ]);

        $types = collect($data['service_types'] ?? []);
        $all = (bool) ($data['all'] ?? false);

        abort_if(! $all && $types->isEmpty(), 422, 'Choose at least one service type.');

        $query = Enquiry::query();

        if (! $all) {
            $real = $types->reject(fn (string $type) => $type === ServiceTypes::NONE)->values();
            $includeNone = $types->contains(ServiceTypes::NONE);

            $query->where(function (Builder $q) use ($real, $includeNone) {
                if ($real->isNotEmpty()) {
                    $q->whereIn('service_type', $real);
                }
                if ($includeNone) {
                    $q->orWhereNull('service_type')->orWhere('service_type', '');
                }
            });
        }

        $batch = (string) Str::uuid();
        $cleared = $query->update([
            'deleted_at' => now(),
            'deleted_by' => $request->user()->id,
            'deleted_batch' => $batch,
        ]);

        return response()->json(['data' => ['cleared' => $cleared, 'batch' => $batch]]);
    }

    public function restoreBatch(Request $request): JsonResponse
    {
        $data = $request->validate(['batch' => ['required', 'uuid']]);

        $restored = Enquiry::onlyTrashed()->where('deleted_batch', $data['batch'])->update($this->restoredColumns());

        return response()->json(['message' => 'Restored', 'restored' => $restored]);
    }

    /** @return array<string, null> */
    private function restoredColumns(): array
    {
        return ['deleted_at' => null, 'deleted_by' => null, 'deleted_batch' => null];
    }
}
