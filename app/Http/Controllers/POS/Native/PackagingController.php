<?php

namespace App\Http\Controllers\POS\Native;

use App\Models\PackagingAdjustment;
use App\Services\PackagingService;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;

class PackagingController extends NativePosController
{
    private const REASONS = ['Tambahan dari gudang', 'Rusak', 'Hilang', 'Dipakai event', 'Lainnya'];

    public function __construct(private readonly PackagingService $packaging)
    {
    }

    public function index(): JsonResponse
    {
        $session = $this->activeSession();
        $adjustments = $session
            ? PackagingAdjustment::where('cash_session_id', $session->id)
                ->with(['packagingItem', 'requestedBy'])
                ->orderByDesc('id')
                ->get()
            : collect();

        return $this->ok([
            'has_active_session' => $session !== null,
            'session_number' => $session?->session_number,
            'items' => $this->packaging->activeItems()->map(fn ($item) => $item->only(['id', 'name', 'unit']))->values(),
            'reasons' => self::REASONS,
            'adjustments' => $adjustments->map(fn (PackagingAdjustment $row) => [
                'id' => $row->id,
                'packaging_item_id' => $row->packaging_item_id,
                'packaging_item_name' => $row->packagingItem?->name ?? '-',
                'unit' => $row->packagingItem?->unit ?? 'pcs',
                'type' => $row->type,
                'qty' => (float) $row->qty,
                'reason' => $row->reason,
                'note' => $row->note,
                'status' => $row->status,
                'requested_by_name' => $row->requestedBy?->name,
                'created_at' => $row->created_at?->format('d M H:i'),
            ])->values(),
        ]);
    }

    public function store(Request $request): JsonResponse
    {
        $validated = $request->validate([
            'type' => 'required|in:in,out',
            'reason' => 'required|string|max:150',
            'note' => 'nullable|string|max:500',
            'items' => 'required|array',
            'items.*' => 'nullable|numeric|min:0',
        ], [], ['reason' => 'alasan']);
        $session = $this->requireActiveSession();

        $rows = collect($validated['items'])
            ->only($this->packaging->activeItems()->pluck('id')->all())
            ->filter(fn ($qty) => (float) $qty > 0);
        if ($rows->isEmpty()) {
            return $this->fail('Isi jumlah minimal satu item packaging.');
        }

        DB::transaction(fn () => $rows->each(fn ($qty, $itemId) => PackagingAdjustment::create([
            'cash_session_id' => $session->id,
            'outlet_id' => $session->outlet_id,
            'packaging_item_id' => (int) $itemId,
            'type' => $validated['type'],
            'qty' => (float) $qty,
            'reason' => $validated['reason'],
            'note' => $validated['note'] ?? null,
            'status' => 'pending',
            'requested_by' => $request->user()->id,
        ])));

        return $this->ok(
            ['created_count' => $rows->count()],
            "{$rows->count()} item dikirim dan menunggu approval backoffice.",
            201
        );
    }
}
