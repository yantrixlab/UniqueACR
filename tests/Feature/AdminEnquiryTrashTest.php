<?php

namespace Tests\Feature;

use App\Enums\UserRole;
use App\Models\Enquiry;
use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Http;
use Laravel\Sanctum\Sanctum;
use Tests\TestCase;

class AdminEnquiryTrashTest extends TestCase
{
    use RefreshDatabase;

    protected function setUp(): void
    {
        parent::setUp();

        Http::fake();
    }

    private function actingAsRole(UserRole $role): User
    {
        $user = User::factory()->create(['role' => $role->value, 'is_active' => true]);
        Sanctum::actingAs($user);

        return $user;
    }

    private function enquiry(string $serviceType = 'Repair', string $source = 'service_booking'): Enquiry
    {
        return Enquiry::create([
            'name' => 'Asha', 'phone' => '9', 'message' => 'm', 'service_type' => $serviceType,
            'source_type' => $source, 'status' => 'pending',
        ]);
    }

    public function test_editor_can_delete_and_undo_their_own_delete(): void
    {
        $editor = $this->actingAsRole(UserRole::Editor);
        $enquiry = $this->enquiry();

        $this->deleteJson("/api/admin/enquiries/{$enquiry->id}")->assertOk();
        $this->assertSoftDeleted('enquiries', ['id' => $enquiry->id, 'deleted_by' => $editor->id]);

        $this->postJson("/api/admin/enquiries/{$enquiry->id}/restore")->assertOk();
        $this->assertNotSoftDeleted('enquiries', ['id' => $enquiry->id]);
    }

    public function test_editor_cannot_restore_something_someone_else_deleted(): void
    {
        $admin = $this->actingAsRole(UserRole::Admin);
        $enquiry = $this->enquiry();
        $this->deleteJson("/api/admin/enquiries/{$enquiry->id}")->assertOk();

        $this->actingAsRole(UserRole::Editor);
        $this->postJson("/api/admin/enquiries/{$enquiry->id}/restore")->assertForbidden();
        $this->assertSoftDeleted('enquiries', ['id' => $enquiry->id, 'deleted_by' => $admin->id]);
    }

    public function test_trash_is_super_admin_only(): void
    {
        $this->actingAsRole(UserRole::Editor);
        $this->getJson('/api/admin/trash/enquiries')->assertForbidden();
        $this->postJson('/api/admin/enquiries/clear', ['all' => true])->assertForbidden();
        $this->deleteJson('/api/admin/trash', ['all' => true])->assertForbidden();

        $this->actingAsRole(UserRole::SuperAdmin);
        $this->getJson('/api/admin/trash/enquiries')->assertOk();
    }

    public function test_super_admin_sees_trash_restores_and_deletes_forever(): void
    {
        $editor = $this->actingAsRole(UserRole::Editor);
        $a = $this->enquiry();
        $b = $this->enquiry('AMC');
        $this->deleteJson("/api/admin/enquiries/{$a->id}")->assertOk();
        $this->deleteJson("/api/admin/enquiries/{$b->id}")->assertOk();

        $this->actingAsRole(UserRole::SuperAdmin);
        $this->getJson('/api/admin/trash/enquiries')
            ->assertOk()
            ->assertJsonCount(2, 'data')
            ->assertJsonPath('data.0.deleted_by_email', $editor->email);

        $this->postJson('/api/admin/trash/restore', ['ids' => [$a->id]])->assertOk()->assertJsonPath('restored', 1);
        $this->assertNotSoftDeleted('enquiries', ['id' => $a->id]);

        $this->deleteJson('/api/admin/trash', ['all' => true])->assertOk()->assertJsonPath('deleted', 1);
        $this->assertDatabaseMissing('enquiries', ['id' => $b->id]);
        $this->assertDatabaseHas('enquiries', ['id' => $a->id]);
    }

    public function test_clear_by_service_type_can_be_undone_as_a_batch(): void
    {
        $this->actingAsRole(UserRole::SuperAdmin);
        $repair = $this->enquiry('Repair');
        $repair2 = $this->enquiry('Repair', 'general');
        $amc = $this->enquiry('AMC');
        $none = $this->enquiry('');

        $response = $this->postJson('/api/admin/enquiries/clear', ['service_types' => ['Repair', '__none__']])
            ->assertOk()
            ->assertJsonPath('data.cleared', 3);

        $this->assertNotSoftDeleted('enquiries', ['id' => $amc->id]);
        $this->assertSoftDeleted('enquiries', ['id' => $repair->id]);
        $this->assertSoftDeleted('enquiries', ['id' => $repair2->id]);
        $this->assertSoftDeleted('enquiries', ['id' => $none->id]);

        $this->postJson('/api/admin/enquiries/restore-batch', ['batch' => $response->json('data.batch')])
            ->assertOk()->assertJsonPath('restored', 3);
        $this->assertNotSoftDeleted('enquiries', ['id' => $repair->id]);
    }

    public function test_clear_requires_a_selection_unless_all(): void
    {
        $this->actingAsRole(UserRole::SuperAdmin);
        $this->enquiry();

        $this->postJson('/api/admin/enquiries/clear', [])->assertStatus(422);
        $this->postJson('/api/admin/enquiries/clear', ['all' => true])->assertOk()->assertJsonPath('data.cleared', 1);
    }

    public function test_service_types_endpoint_hides_counts_from_non_super_admins(): void
    {
        $this->enquiry('Repair');

        $this->actingAsRole(UserRole::Editor);
        $this->getJson('/api/admin/service-types')->assertOk()
            ->assertJsonPath('data.booking_types.0', 'Installation')
            ->assertJsonMissingPath('data.breakdown');

        $this->actingAsRole(UserRole::SuperAdmin);
        $this->getJson('/api/admin/service-types')->assertOk()
            ->assertJsonPath('data.breakdown.0.value', 'Repair')
            ->assertJsonPath('data.breakdown.0.count', 1);
    }
}
