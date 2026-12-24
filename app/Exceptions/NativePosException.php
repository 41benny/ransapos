<?php

namespace App\Exceptions;

use Exception;
use Illuminate\Http\JsonResponse;

/**
 * Penolakan yang wajar di API POS native (kode salah, sesi habis, dll).
 * Dirender sebagai JSON dan tidak dicatat sebagai error aplikasi.
 */
class NativePosException extends Exception
{
    public function __construct(
        string $message,
        public readonly int $status = 422,
        public readonly string $errorCode = 'rejected',
    ) {
        parent::__construct($message);
    }

    public function report(): bool
    {
        return true; // Sudah ditangani; jangan masuk log error.
    }

    public function render(): JsonResponse
    {
        return response()->json([
            'success' => false,
            'message' => $this->getMessage(),
            'code' => $this->errorCode,
        ], $this->status);
    }
}
