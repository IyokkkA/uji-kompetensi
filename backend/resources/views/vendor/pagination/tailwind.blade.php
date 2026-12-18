{{--
  Paginasi versi Indonesia.

  Bawaan Laravel berbunyi "Showing 1 to 10 of 55 results" — bahasa Inggris di tengah
  panel berbahasa Indonesia, dan tombolnya gelap sehingga paling menonjol di halaman.

  Dipakai otomatis oleh semua halaman ({{ $users->links() }} dan sejenisnya) karena
  menggantikan view bawaan `pagination::tailwind`.
--}}
@if ($paginator->hasPages())
  <div class="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3 px-4 py-3 border-t border-slate-100">

    <p class="text-xs text-slate-500">
      Menampilkan
      <span class="font-semibold text-slate-700">{{ $paginator->firstItem() }}</span>–<span class="font-semibold text-slate-700">{{ $paginator->lastItem() }}</span>
      dari <span class="font-semibold text-slate-700">{{ $paginator->total() }}</span> data
    </p>

    <nav class="flex items-center gap-1" aria-label="Navigasi halaman">
      {{-- Sebelumnya --}}
      @if ($paginator->onFirstPage())
        <span class="px-3 py-1.5 rounded-lg border border-slate-100 text-slate-300 text-xs" aria-disabled="true">Sebelumnya</span>
      @else
        <a href="{{ $paginator->previousPageUrl() }}" rel="prev"
           class="px-3 py-1.5 rounded-lg border border-slate-200 text-slate-600 text-xs font-semibold hover:bg-slate-50 transition">Sebelumnya</a>
      @endif

      {{-- Nomor halaman --}}
      @foreach ($elements as $element)
        @if (is_string($element))
          <span class="px-2 text-slate-400 text-xs">{{ $element }}</span>
        @endif

        @if (is_array($element))
          @foreach ($element as $page => $url)
            @if ($page == $paginator->currentPage())
              <span aria-current="page" class="min-w-8 text-center px-2.5 py-1.5 rounded-lg bg-green-600 text-white text-xs font-bold">{{ $page }}</span>
            @else
              <a href="{{ $url }}" class="min-w-8 text-center px-2.5 py-1.5 rounded-lg border border-slate-200 text-slate-600 text-xs font-semibold hover:bg-slate-50 transition">{{ $page }}</a>
            @endif
          @endforeach
        @endif
      @endforeach

      {{-- Berikutnya --}}
      @if ($paginator->hasMorePages())
        <a href="{{ $paginator->nextPageUrl() }}" rel="next"
           class="px-3 py-1.5 rounded-lg border border-slate-200 text-slate-600 text-xs font-semibold hover:bg-slate-50 transition">Berikutnya</a>
      @else
        <span class="px-3 py-1.5 rounded-lg border border-slate-100 text-slate-300 text-xs" aria-disabled="true">Berikutnya</span>
      @endif
    </nav>
  </div>
@endif
