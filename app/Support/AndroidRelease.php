<?php

namespace App\Support;

/**
 * APK kasir resmi yang dibagikan server: `ransa-pos.apk` + `version.json`.
 * Keduanya dibuat oleh `gradlew publishRelease` (lihat android-pos/README.md).
 */
class AndroidRelease
{
    private function __construct(
        public readonly string $path,
        public readonly int $versionCode,
        public readonly string $versionName,
        public readonly string $applicationId,
        public readonly string $sha256,
        public readonly int $size,
        public readonly string $notes,
    ) {
    }

    /** Null bila belum ada rilis, atau APK dan info versinya tidak sepasang (misalnya `git pull` belum tuntas). */
    public static function current(): ?self
    {
        $directory = rtrim((string) config('pos.android_release_dir'), '/\\');
        $path = $directory . '/ransa-pos.apk';
        $info = $directory . '/version.json';
        if (!is_file($path) || !is_file($info)) {
            return null;
        }

        $meta = json_decode((string) file_get_contents($info), true);
        if (!is_array($meta) || (int) ($meta['version_code'] ?? 0) < 1
            || (int) ($meta['size'] ?? 0) !== filesize($path)
            || !preg_match('/^[0-9a-f]{64}$/', (string) ($meta['sha256'] ?? ''))) {
            return null;
        }

        return new self(
            $path,
            (int) $meta['version_code'],
            (string) ($meta['version_name'] ?? ''),
            (string) ($meta['application_id'] ?? ''),
            $meta['sha256'],
            (int) $meta['size'],
            (string) ($meta['notes'] ?? ''),
        );
    }

    /** @return array<string, int|string> */
    public function toApi(): array
    {
        return [
            'version_code' => $this->versionCode,
            'version_name' => $this->versionName,
            'application_id' => $this->applicationId,
            // Relatif: aplikasi mengunduh dari server yang sedang dipakainya sendiri.
            'download_path' => route('pos.apk.download', absolute: false),
            'sha256' => $this->sha256,
            'size' => $this->size,
            'notes' => $this->notes,
        ];
    }

    public function label(): string
    {
        return "v{$this->versionName}, " . number_format($this->size / 1048576, 1, ',', '.') . ' MB';
    }
}
