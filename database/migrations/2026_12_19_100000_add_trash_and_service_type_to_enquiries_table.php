<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        Schema::table('enquiries', function (Blueprint $table) {
            $table->string('service_type', 80)->nullable()->after('message')->index();
            $table->softDeletes();
            $table->unsignedBigInteger('deleted_by')->nullable()->after('deleted_at');
            $table->uuid('deleted_batch')->nullable()->after('deleted_by')->index();
        });

        // Service type used to live only inside the message text ("Service Type: Repair").
        DB::table('enquiries')
            ->where('message', 'like', '%Service Type:%')
            ->orderBy('id')
            ->chunkById(200, function ($rows): void {
                foreach ($rows as $row) {
                    if (preg_match('/^Service Type:\s*(.+)$/mi', $row->message, $match)) {
                        DB::table('enquiries')->where('id', $row->id)->update(['service_type' => mb_substr(trim($match[1]), 0, 80)]);
                    }
                }
            });
    }

    public function down(): void
    {
        Schema::table('enquiries', function (Blueprint $table) {
            $table->dropIndex(['service_type']);
            $table->dropIndex(['deleted_batch']);
            $table->dropColumn(['service_type', 'deleted_at', 'deleted_by', 'deleted_batch']);
        });
    }
};
