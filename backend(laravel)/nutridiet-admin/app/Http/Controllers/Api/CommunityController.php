<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\CommunityMessage;
use App\Models\CommunityReport;
use App\Support\Plans;
use Illuminate\Http\Request;
use Illuminate\Support\Carbon;

/**
 * Ruang chat komunitas global.
 *
 * Aturan yang membuat fitur ini ringan dan aman:
 *  - Hanya pesan dalam jendela 3 hari terakhir yang ditampilkan. Jendela dihitung
 *    dari tanggal (bukan dari aktivitas), jadi semua pengguna melihat isi yang sama.
 *  - Satu pesan maksimal 500 karakter; tidak ada lampiran gambar.
 *  - Pengguna bisa melaporkan pesan. Admin memutuskan ban/mute.
 */
class CommunityController extends Controller
{
    /** Panjang satu jendela chat, dalam hari. */
    private const WINDOW_DAYS = 3;

    /** GET /api/community/messages */
    public function index(Request $request)
    {
        $user = $request->user();
        [$start, $end] = $this->window();

        $messages = CommunityMessage::query()
            ->with('user:id,name,avatar,plan,premium_until')
            ->where('created_at', '>=', $start)
            ->orderByDesc('created_at')
            ->limit(100)
            ->get()
            ->reverse()
            ->values()
            ->map(fn (CommunityMessage $message) => [
                'id' => $message->id,
                'body' => $message->body,
                'created_at' => $message->created_at?->toIso8601String(),
                'mine' => $message->user_id === $user->id,
                'author' => [
                    'id' => $message->user_id,
                    'name' => $message->user?->name,
                    'avatar' => $message->user?->avatar,
                    // Penanda langganan: dipakai aplikasi untuk memberi tanda khusus
                    // pada pesan pengguna premium di ruang chat.
                    'premium' => Plans::isPremium($message->user),
                ],
            ]);

        return response()->json([
            'window_start' => $start->toIso8601String(),
            'window_ends' => $end->toIso8601String(),
            'window_days' => self::WINDOW_DAYS,
            'can_post' => $this->canPost($user),
            'muted_until' => $user->chat_muted_until?->toIso8601String(),
            'banned' => (bool) $user->chat_banned,
            'messages' => $messages,
        ]);
    }

    /** POST /api/community/messages { body } */
    public function store(Request $request)
    {
        $user = $request->user();

        if ($user->chat_banned) {
            return response()->json([
                'message' => 'Akun ini diblokir dari chat komunitas oleh admin.',
            ], 403);
        }
        if ($user->chat_muted_until && $user->chat_muted_until->isFuture()) {
            return response()->json([
                'message' => 'Kamu sedang dibisukan sampai '
                    . $user->chat_muted_until->format('d M Y H:i') . '.',
            ], 403);
        }

        $data = $request->validate([
            'body' => 'required|string|min:1|max:500',
        ]);

        $body = trim($data['body']);
        if ($body === '') {
            return response()->json(['message' => 'Pesan tidak boleh kosong.'], 422);
        }

        $message = CommunityMessage::create([
            'user_id' => $user->id,
            'body' => $body,
        ]);

        return response()->json([
            'id' => $message->id,
            'body' => $message->body,
            'created_at' => $message->created_at?->toIso8601String(),
            'mine' => true,
            'author' => ['id' => $user->id, 'name' => $user->name, 'avatar' => $user->avatar],
        ], 201);
    }

    /** POST /api/community/report { message_id, reason, note } */
    public function report(Request $request)
    {
        $data = $request->validate([
            'message_id' => 'required|integer|exists:community_messages,id',
            'reason' => 'required|string|in:harassment,spam,hate,other',
            'note' => 'nullable|string|max:300',
        ]);

        $message = CommunityMessage::findOrFail($data['message_id']);
        $user = $request->user();

        if ($message->user_id === $user->id) {
            return response()->json(['message' => 'Pesan sendiri tidak perlu dilaporkan.'], 422);
        }

        $exists = CommunityReport::where('message_id', $message->id)
            ->where('reporter_id', $user->id)
            ->where('status', 'open')
            ->exists();
        if ($exists) {
            return response()->json(['message' => 'Pesan ini sudah kamu laporkan.'], 409);
        }

        CommunityReport::create([
            'message_id' => $message->id,
            'reporter_id' => $user->id,
            'reported_id' => $message->user_id,
            'reason' => $data['reason'],
            'note' => $data['note'] ?? null,
            'status' => 'open',
        ]);

        return response()->json([
            'message' => 'Laporan terkirim. Admin akan memeriksa pesan ini.',
        ], 201);
    }

    private function canPost($user): bool
    {
        if ($user->chat_banned) {
            return false;
        }

        return ! ($user->chat_muted_until && $user->chat_muted_until->isFuture());
    }

    /**
     * Jendela chat saat ini: blok 3 hari yang dihitung dari tanggal 1970.
     * Semua pengguna melihat batas yang sama, dan isi chat "hilang" serentak.
     *
     * @return array{0: Carbon, 1: Carbon}
     */
    private function window(): array
    {
        $now = Carbon::now();
        $days = intdiv((int) $now->copy()->startOfDay()->timestamp, 86400);
        $blockStart = intdiv($days, self::WINDOW_DAYS) * self::WINDOW_DAYS;

        $start = Carbon::createFromTimestamp($blockStart * 86400)->startOfDay();
        $end = $start->copy()->addDays(self::WINDOW_DAYS);

        return [$start, $end];
    }
}
