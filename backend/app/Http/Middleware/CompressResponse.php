<?php

namespace App\Http\Middleware;

use Closure;
use Illuminate\Http\Request;
use Symfony\Component\HttpFoundation\BinaryFileResponse;
use Symfony\Component\HttpFoundation\Response;
use Symfony\Component\HttpFoundation\StreamedResponse;

/**
 * Kompresi gzip untuk respons HTML/JSON.
 *
 * Panel admin mengirim halaman sekitar 50 KB (tabel + banyak kelas Tailwind). Dengan
 * gzip isinya turun ke ~8 KB, jadi halaman terasa jauh lebih cepat pada koneksi lambat
 * dan saat dibuka dari HP.
 *
 * Kenapa lewat middleware, bukan `zlib.output_compression`:
 * - pengaturan itu ada di php.ini (di luar proyek) dan tidak ikut ter-deploy;
 * - middleware ini hanya mengompres yang memang layak dikompres dan tidak menyentuh
 *   berkas statis, unduhan, atau respons yang sudah dikompres.
 */
class CompressResponse
{
    /** Di bawah ukuran ini, biaya kompresi lebih besar daripada penghematannya. */
    private const MIN_BYTES = 1024;

    /** Tipe isi yang aman dikompres (teks). Gambar/PDF/zip sudah terkompres sendiri. */
    private const COMPRESSIBLE = [
        'text/',
        'application/json',
        'application/javascript',
        'application/xml',
        'application/xhtml+xml',
        'image/svg+xml',
    ];

    public function handle(Request $request, Closure $next): Response
    {
        $response = $next($request);

        if (! $this->shouldCompress($request, $response)) {
            return $response;
        }

        $content = $response->getContent();
        if ($content === false || strlen($content) < self::MIN_BYTES) {
            return $response;
        }

        $compressed = gzencode($content, 6);
        if ($compressed === false) {
            return $response;
        }

        $response->setContent($compressed);
        $response->headers->set('Content-Encoding', 'gzip');
        $response->headers->set('Content-Length', (string) strlen($compressed));
        $response->headers->remove('Transfer-Encoding');
        // Klien/proxy yang menyimpan respons harus membedakan versi terkompresi.
        $response->headers->set('Vary', 'Accept-Encoding', false);

        return $response;
    }

    private function shouldCompress(Request $request, Response $response): bool
    {
        if ($response instanceof BinaryFileResponse || $response instanceof StreamedResponse) {
            return false;
        }
        if (! $response->isSuccessful()) {
            return false;
        }
        if ($response->headers->has('Content-Encoding')) {
            return false;
        }
        if (! str_contains($request->headers->get('Accept-Encoding', ''), 'gzip')) {
            return false;
        }

        $contentType = (string) $response->headers->get('Content-Type', '');
        foreach (self::COMPRESSIBLE as $prefix) {
            if (str_starts_with($contentType, $prefix)) {
                return true;
            }
        }

        return false;
    }
}
