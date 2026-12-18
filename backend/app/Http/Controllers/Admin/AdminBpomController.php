<?php

namespace App\Http\Controllers\Admin;

use App\Http\Controllers\Controller;
use App\Models\BpomCatalogue;
use Illuminate\Http\Request;

/**
 * Katalog produk terdaftar BPOM (fakta pendaftaran resmi).
 *
 * Halaman ini sengaja terpisah dari "Kelola Makanan": isi BPOM adalah data pendaftaran,
 * bukan nilai gizi. Produk baru bisa dipakai di aplikasi setelah gizinya diisi dari label.
 */
class AdminBpomController extends Controller
{
    public function index(Request $request)
    {
        $search = trim((string) $request->input('search'));
        $filter = $request->input('status');

        // Kolom yang benar-benar ditampilkan saja (katalog menyimpan banyak kolom mentah).
        $items = BpomCatalogue::query()
            ->select(['id', 'name', 'brand', 'package_code', 'registrar', 'valid_until', 'kcal_100g', 'food_id'])
            ->when($search !== '', function ($q) use ($search) {
                $q->where(function ($inner) use ($search) {
                    $inner->where('name', 'like', '%' . $search . '%')
                        ->orWhere('brand', 'like', '%' . $search . '%')
                        ->orWhere('package_code', 'like', '%' . $search . '%')
                        ->orWhere('registrar', 'like', '%' . $search . '%');
                });
            })
            ->when($filter === 'used', fn ($q) => $q->whereNotNull('food_id'))
            ->when($filter === 'nutrition', fn ($q) => $q->whereNotNull('kcal_100g'))
            ->when($filter === 'missing', fn ($q) => $q->whereNull('kcal_100g')->whereNull('food_id'))
            ->orderBy('name')
            ->paginate(25)
            ->withQueryString();

        // Tiga COUNT(*) untuk angka ringkasan; dihitung ulang maksimal sekali per menit
        // supaya tidak menambah beban setiap halaman dibuka.
        $stats = \Illuminate\Support\Facades\Cache::remember('admin:bpom-stats', 60, fn () => [
            'total' => BpomCatalogue::count(),
            'used' => BpomCatalogue::whereNotNull('food_id')->count(),
            'nutrition' => BpomCatalogue::whereNotNull('kcal_100g')->count(),
        ]);

        return view('admin.bpom.index', compact('items', 'search', 'filter', 'stats'));
    }

    /** Tandai satu produk BPOM sebagai bahan makanan (dipakai admin dari halaman makanan). */
    public function link(Request $request, BpomCatalogue $item)
    {
        $data = $request->validate(['food_id' => 'required|exists:foods,id']);

        $food = \App\Models\Food::find($data['food_id']);
        if ($item->food_id !== null && (int) $item->food_id !== (int) $food->id) {
            return back()->with('error', 'Produk ini sudah terhubung ke makanan lain. Lepaskan dulu di halaman makanan.');
        }

        $item->update(['food_id' => $food->id]);

        return back()->with('success', "Produk BPOM dihubungkan ke \"{$food->name}\".");
    }
}
