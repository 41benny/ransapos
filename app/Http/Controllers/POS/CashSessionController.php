<?php

namespace App\Http\Controllers\POS;

use App\Http\Controllers\Controller;
use App\Http\Requests\POS\OpenCashSessionRequest;
use App\Http\Requests\POS\CloseCashSessionRequest;
use App\Models\CashSession;
use App\Models\PackagingAdjustment;
use App\Models\PackagingItem;
use App\Services\CashSessionService;
use App\Services\PackagingService;
use App\Services\PosDrawerExpenseService;
use App\Services\ShiftReportService;
use Exception;

class CashSessionController extends Controller
{
    protected CashSessionService $cashSessionService;

    protected PackagingService $packagingService;

    protected PosDrawerExpenseService $drawerExpenseService;

    public function __construct(
        CashSessionService $cashSessionService,
        PackagingService $packagingService,
        PosDrawerExpenseService $drawerExpenseService
    ) {
        $this->cashSessionService = $cashSessionService;
        $this->packagingService = $packagingService;
        $this->drawerExpenseService = $drawerExpenseService;
    }

    /**
     * Tampilkan form buka shift
     */
    public function open()
    {
        // Cek apakah sudah ada session aktif
        $activeSession = $this->cashSessionService->getActiveSessionFor();
        
        if ($activeSession) {
            return redirect()
                ->route('pos.dashboard')
                ->with('warning', 'Anda sudah memiliki shift yang aktif. Tutup shift terlebih dahulu.');
        }

        // Gunakan outlet dari user yang login
        $userOutlet = auth()->user()->outlet;

        $packagingItems = $this->packagingService->activeItems();
        $packagingDefaults = $userOutlet
            ? $this->packagingService->openingDefaults($userOutlet->id)
            : [];

        // Rantai modal: modal awal mengikuti modal disisakan shift sebelumnya
        // (SHIFT-01). Hanya berlaku saat modul laci aktif — kalau flag mati,
        // perilaku lama dipertahankan supaya tidak ada yang berubah diam-diam.
        $suggestedOpening = null;
        if ($userOutlet && $this->drawerExpenseService->isEnabled()) {
            $suggestedOpening = $this->cashSessionService->suggestedOpeningBalance($userOutlet->id);
        }

        $canOverrideOpening = auth()->user()->hasPermission('pos.session.override_opening')
            || auth()->user()->hasRole(['admin', 'manager', 'superadmin']);

        $shiftAttendance = app(\App\Services\ShiftAttendanceService::class);
        $attendanceBlock = $shiftAttendance->openingBlockReason(auth()->user(), $userOutlet);
        $clockedInToday = $userOutlet?->require_attendance_before_open
            ? $shiftAttendance->clockedInToday($userOutlet)
            : null;

        return view('pos.sessions.open', compact(
            'userOutlet',
            'packagingItems',
            'packagingDefaults',
            'suggestedOpening',
            'canOverrideOpening',
            'attendanceBlock',
            'clockedInToday'
        ));
    }

    /**
     * Proses buka shift
     */
    public function store(OpenCashSessionRequest $request)
    {
        try {
            $posDevice = $request->attributes->get('pos_device');

            $data = $request->validated();

            // Modal awal yang menyimpang dari rantai wajib meninggalkan jejak.
            // Tanpa ini, override-nya lolos tanpa bekas dan angka selisih shift
            // berikutnya jadi tidak bisa dipertanggungjawabkan ke siapa pun.
            $overrideReason = trim((string) ($data['opening_override_reason'] ?? ''));
            unset($data['opening_override_reason']);

            if ($overrideReason !== '') {
                $data['notes'] = trim(($data['notes'] ?? '') . "\n[Modal awal diubah oleh "
                    . auth()->user()->name . "] " . $overrideReason);
            }

            $session = $this->cashSessionService->openSession(
                $data,
                auth()->user(),
                $posDevice?->id,
                $request->ip()
            );

            // Simpan stok awal packaging (saldo dari closing kemarin, atau input manual shift pertama).
            $packaging = $request->input('packaging', []);
            if (is_array($packaging) && ! empty($packaging)) {
                $this->packagingService->saveOpenings($session, $packaging, auth()->user());
            }

            // Penerimaan Pagi → simpan sebagai adjustment pending (butuh approval).
            $received = $request->input('packaging_received', []);
            $receivedCount = 0;
            if (is_array($received)) {
                $validItemIds = PackagingItem::pluck('id')->all();
                foreach ($received as $itemId => $qty) {
                    $qty = (float) $qty;
                    if ($qty > 0 && in_array((int) $itemId, $validItemIds, true)) {
                        PackagingAdjustment::create([
                            'cash_session_id'   => $session->id,
                            'outlet_id'         => $session->outlet_id,
                            'packaging_item_id' => (int) $itemId,
                            'type'              => 'in',
                            'qty'               => $qty,
                            'reason'            => 'Penerimaan Pagi',
                            'note'              => null,
                            'status'            => 'pending',
                            'requested_by'      => auth()->id(),
                        ]);
                        $receivedCount++;
                    }
                }
            }

            $successMsg = "Shift berhasil dibuka! Session: {$session->session_number}";
            if ($receivedCount > 0) {
                $successMsg .= " — {$receivedCount} item penerimaan pagi menunggu approval.";
            }

            return redirect()
                ->route('pos.dashboard')
                ->with('success', $successMsg);

        } catch (Exception $e) {
            return redirect()
                ->back()
                ->withInput()
                ->with('error', 'Gagal membuka shift: ' . $e->getMessage());
        }
    }

    /**
     * Tampilkan form tutup shift
     */
    public function close()
    {
        // Ambil session aktif
        $activeSession = $this->cashSessionService->getActiveSessionFor();
        
        if (!$activeSession) {
            return redirect()
                ->route('pos.dashboard')
                ->with('warning', 'Tidak ada shift aktif yang bisa ditutup.');
        }

        // Load sales untuk ringkasan
        $activeSession->load(['sales' => function($query) {
            $query->where('status', 'completed')
                ->with('payments.paymentMethod');
        }]);

        // Calculate Payment Method Stats
        $paymentStats = [];
        foreach ($activeSession->sales as $sale) {
            foreach ($sale->payments as $payment) {
                $methodName = $payment->paymentMethod->name ?? 'Unknown';
                if (!isset($paymentStats[$methodName])) {
                    $paymentStats[$methodName] = [
                        'name' => $methodName,
                        'count' => 0,
                        'total' => 0
                    ];
                }
                $paymentStats[$methodName]['count']++;
                $paymentStats[$methodName]['total'] += $payment->amount;
            }
        }

        // Data closing packaging
        $packaging = $this->packagingService->closingContext($activeSession);

        // Modul Pengeluaran Kios. Saat flag mati, layar closing memakai panel
        // rekonsiliasi lama supaya tidak ada perubahan perilaku sama sekali.
        $drawerEnabled = $this->drawerExpenseService->isEnabled()
            && ! $activeSession->isBackdateCorrection();

        $drawerExpenses = collect();
        $drawerCashIns = collect();
        if ($drawerEnabled) {
            $this->drawerExpenseService->recalculateSessionTotals($activeSession);
            $activeSession->refresh();
            $drawerExpenses = $this->drawerExpenseService->expensesFor($activeSession);
            $drawerCashIns = $this->drawerExpenseService->cashInsFor($activeSession);
        }

        return view('pos.sessions.close', compact(
            'activeSession',
            'paymentStats',
            'packaging',
            'drawerEnabled',
            'drawerExpenses',
            'drawerCashIns'
        ) + [
            'differenceTolerance' => $this->drawerExpenseService->differenceTolerance(),
            'pendingClockOuts' => app(\App\Services\ShiftAttendanceService::class)->pendingClockOuts($activeSession),
        ]);
    }

    /**
     * Cetak Laporan Shift (Thermal)
     */
    public function print(CashSession $cashSession)
    {
        // Pastikan user punya akses ke session outlet ini
        if ($cashSession->outlet_id !== auth()->user()->outlet_id && !auth()->user()->hasRole(['admin', 'manager', 'superadmin'])) {
            abort(403);
        }

        $stats = app(ShiftReportService::class)->stats($cashSession);

        return view('pos.sessions.print', array_merge(['session' => $cashSession], $stats));
    }

    /**
     * Proses tutup shift
     */
    public function closeStore(CloseCashSessionRequest $request, CashSession $cashSession)
    {
        try {
            $posDevice = $request->attributes->get('pos_device');

            $session = \Illuminate\Support\Facades\DB::transaction(function () use ($request, $cashSession, $posDevice) {
                app(\App\Services\ShiftAttendanceService::class)->assertCanClose($cashSession);
                $packagingPhysical = $request->input('packaging_physical', []);
                if (is_array($packagingPhysical) && ! empty($packagingPhysical)) {
                    $this->packagingService->saveClosings($cashSession, $packagingPhysical);
                }

                return $this->cashSessionService->closeSession(
                    $cashSession,
                    (float) $request->actual_balance,
                    $request->notes,
                    $posDevice?->id,
                    $request->ip(),
                    $request->filled('retained_balance') ? (float) $request->retained_balance : 0.0
                );
            });

            $diffMessage = '';
            if ($session->difference > 0) {
                $diffMessage = ' (Lebih Rp ' . number_format($session->difference, 0, ',', '.') . ')';
            } elseif ($session->difference < 0) {
                $diffMessage = ' (Kurang Rp ' . number_format(abs($session->difference), 0, ',', '.') . ')';
            }

            return redirect()
                ->route('pos.dashboard')
                ->with('success', "Shift berhasil ditutup!{$diffMessage}");

        } catch (Exception $e) {
            return redirect()
                ->back()
                ->withInput()
                ->with('error', 'Gagal menutup shift: ' . $e->getMessage());
        }
    }
}
