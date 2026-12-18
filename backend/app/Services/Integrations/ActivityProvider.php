<?php

namespace App\Services\Integrations;

/**
 * Satu platform aktivitas yang bisa disambungkan ke Nutridiet.
 *
 * Alur OAuth selalu sama: aplikasi minta URL izin -> pengguna menyetujui di browser
 * platform -> platform mengembalikan "code" ke server -> server menukarnya dengan
 * token. Token disimpan di server, aplikasi hanya tahu status "terhubung".
 */
interface ActivityProvider
{
    /** Kunci internal, dipakai di URL dan database (mis. "strava"). */
    public function key(): string;

    /** Nama yang tampil di aplikasi. */
    public function label(): string;

    /** True kalau client id/secret sudah diisi di .env server. */
    public function isConfigured(): bool;

    /** Alamat halaman izin platform. */
    public function authorizeUrl(string $state): string;

    /**
     * Tukar "code" dari platform menjadi token.
     *
     * @return array{access_token: string, refresh_token: ?string, expires_in: ?int}
     */
    public function exchange(string $code): array;

    /** Nama pemilik akun di platform, supaya pengguna yakin akun mana yang tersambung. */
    public function profile(string $accessToken): array;

    /** Ringkasan aktivitas terbaru dari platform. */
    public function summary(string $accessToken): array;
}
