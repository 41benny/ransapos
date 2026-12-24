<?php

namespace Tests\Feature;

use App\Models\Role;
use App\Models\User;
use App\Support\AndroidRelease;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\File;
use Tests\TestCase;

class AndroidReleaseTest extends TestCase
{
    use RefreshDatabase;

    private string $directory;

    protected function setUp(): void
    {
        parent::setUp();
        $this->directory = storage_path('framework/testing/android-' . uniqid());
        File::ensureDirectoryExists($this->directory);
        config(['pos.android_release_dir' => $this->directory]);
    }

    protected function tearDown(): void
    {
        File::deleteDirectory($this->directory);
        parent::tearDown();
    }

    private function publish(array $meta = [], string $apk = 'isi-apk'): void
    {
        File::put($this->directory . '/ransa-pos.apk', $apk);
        File::put($this->directory . '/version.json', json_encode(array_replace([
            'version_code' => 7,
            'version_name' => '1.4.0',
            'application_id' => 'id.ransapos.pos',
            'sha256' => hash('sha256', $apk),
            'size' => strlen($apk),
            'notes' => 'Perbaikan cetak.',
        ], $meta)));
    }

    public function test_apk_and_version_are_public_and_match(): void
    {
        $this->publish();

        $release = $this->getJson('/pos/native-api/app-version')->assertOk()->json('data.release');
        $this->assertSame([7, '1.4.0', 'id.ransapos.pos', '/pos/apk', 'Perbaikan cetak.'], [
            $release['version_code'], $release['version_name'], $release['application_id'], $release['download_path'], $release['notes'],
        ]);

        $download = $this->get($release['download_path'])->assertOk()->assertDownload('GanxiePOS-1.4.0.apk')
            ->assertHeader('Content-Type', 'application/vnd.android.package-archive');
        $this->assertSame($release['sha256'], hash_file('sha256', $download->baseResponse->getFile()->getPathname()));
        $this->assertSame([], $download->headers->getCookies());
    }

    public function test_nothing_is_offered_without_a_complete_release(): void
    {
        $assertNone = function (): void {
            $this->getJson('/pos/native-api/app-version')->assertOk()->assertJsonPath('data.release', null);
            $this->get('/pos/apk')->assertNotFound();
            $this->get('/login')->assertOk()->assertDontSee('/pos/apk');
        };

        $assertNone();

        // `git pull` baru menulis salah satu berkas.
        $this->publish(['size' => 999]);
        $assertNone();

        File::put($this->directory . '/version.json', '{rusak');
        $assertNone();
    }

    public function test_login_and_device_pages_link_to_the_apk(): void
    {
        $this->publish();
        $this->get('/login')->assertOk()->assertSee('/pos/apk')->assertSee('v1.4.0');

        $admin = User::factory()->create([
            'role_id' => Role::firstOrCreate(['name' => 'superadmin'], ['display_name' => 'Superadmin'])->id,
            'is_active' => true,
        ]);
        $this->actingAs($admin)->get(route('admin.pos-devices.index'))->assertOk()->assertSee(route('pos.apk.download'));
    }

    /** Berkas rilis yang ikut ke git harus sepasang; tablet menolak APK yang sidik jarinya beda. */
    public function test_committed_release_is_consistent(): void
    {
        config(['pos.android_release_dir' => resource_path('android')]);
        $release = AndroidRelease::current();

        $this->assertNotNull($release, 'Jalankan `gradlew publishRelease` di android-pos.');
        $this->assertSame($release->sha256, hash_file('sha256', $release->path));
        $this->assertSame('id.ransapos.pos', $release->applicationId);
    }
}
