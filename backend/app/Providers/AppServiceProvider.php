<?php

namespace App\Providers;

use Illuminate\Support\Facades\Http;
use Illuminate\Support\ServiceProvider;

class AppServiceProvider extends ServiceProvider
{
    /**
     * Register any application services.
     */
    public function register(): void
    {
        //
    }

    /**
     * Bootstrap any application services.
     */
    public function boot(): void
    {
        $this->trustLocalCertificateBundle();
    }

    /**
     * PHP di Windows (XAMPP) biasanya tidak punya CA bundle: `curl.cainfo` dan
     * `openssl.cafile` kosong. Akibatnya setiap panggilan HTTPS keluar gagal dengan
     * "cURL error 60: SSL certificate problem" — dulu ini yang membuat login Google
     * menjawab "Token Google tidak valid" padahal tokennya benar, dan juga bisa
     * menggagalkan pembuatan invoice Xendit.
     *
     * Bundel CA ikut disimpan di storage/app/cacert.pem supaya perilakunya sama di
     * komputer mana pun (tidak bergantung pada php.ini).
     */
    private function trustLocalCertificateBundle(): void
    {
        $bundle = storage_path('app/cacert.pem');

        if (! is_file($bundle)) {
            return;
        }

        Http::globalOptions(['verify' => $bundle]);
    }
}
