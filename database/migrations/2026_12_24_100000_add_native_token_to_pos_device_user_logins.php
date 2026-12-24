<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * Token login aplikasi POS Android, satu per pasangan perangkat + user.
 *
 * Disimpan di database (bukan token terenkripsi yang berdiri sendiri) supaya
 * logout dan pencabutan perangkat langsung berlaku.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::table('pos_device_user_logins', function (Blueprint $table) {
            $table->string('native_token_hash', 64)->nullable()->after('last_login_at');
            $table->timestamp('native_token_expires_at')->nullable()->after('native_token_hash');
        });
    }

    public function down(): void
    {
        Schema::table('pos_device_user_logins', function (Blueprint $table) {
            $table->dropColumn(['native_token_hash', 'native_token_expires_at']);
        });
    }
};
