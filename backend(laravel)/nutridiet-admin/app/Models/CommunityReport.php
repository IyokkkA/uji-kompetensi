<?php

namespace App\Models;

use Illuminate\Database\Eloquent\Model;
use Illuminate\Database\Eloquent\Relations\BelongsTo;

class CommunityReport extends Model
{
    protected $fillable = [
        'message_id', 'reporter_id', 'reported_id', 'reason', 'note', 'status', 'decided_at',
    ];

    protected $casts = ['decided_at' => 'datetime'];

    public function message(): BelongsTo
    {
        return $this->belongsTo(CommunityMessage::class);
    }

    public function reporter(): BelongsTo
    {
        return $this->belongsTo(User::class, 'reporter_id');
    }

    public function reported(): BelongsTo
    {
        return $this->belongsTo(User::class, 'reported_id');
    }
}
