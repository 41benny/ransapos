<?php

return [
    'device_enforce' => env('POS_DEVICE_ENFORCE', false),
    'device_cookie' => env('POS_DEVICE_COOKIE', 'pos_device_token'),
    'pairing_ttl_minutes' => env('POS_DEVICE_PAIRING_TTL', 15),
    // Umur token login aplikasi POS Android.
    'native_token_ttl_days' => env('POS_NATIVE_TOKEN_TTL_DAYS', 30),
    // Isi folder ini dibuat oleh `gradlew publishRelease`.
    'android_release_dir' => env('POS_ANDROID_RELEASE_DIR') ?: resource_path('android'),
    'token_ttl_days' => env('POS_DEVICE_TOKEN_TTL_DAYS', 365),
];
