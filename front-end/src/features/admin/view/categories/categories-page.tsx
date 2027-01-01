"use client";

import { Badge } from "@/shared/ui/badge";
import { Textarea } from "@/shared/ui/textarea";
import { Select } from "@/shared/ui/select";
import { SiteHeader } from "@/shared/layout/site-header";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { Button } from "@/shared/ui/button";
import { FormField } from "@/shared/ui/form-field";
import { EmptyState, Skeleton } from "@/shared/ui/skeleton";
import {
  CategoryIcon,
  categoryIconOptions,
} from "@/shared/components/category-icon";
import { AdminSearch } from "@/shared/components/admin-search";
import { useAdminCategoriesViewModel } from "@/features/admin/view-model/use-categories";

export function AdminCategoriesPage() {
  const {
    categories,
    form,
    editingId,
    fieldErrors,
    error,
    loading,
    saving,
    toggleBusy,
    toggleTarget,
    setToggleTarget,
    search,
    setSearch,
    filteredCategories,
    updateForm,
    startEditing,
    resetForm,
    submit,
    setCategoryActive,
  } = useAdminCategoriesViewModel();

  const inputClass =
    "min-h-11 w-full rounded-md border border-border bg-surface px-3 text-sm";

  return (
    <main id="main-content" className="min-h-screen bg-bg">
      <SiteHeader />
      <section
        id="content-start"
        tabIndex={-1}
        className="mx-auto max-w-[1600px] scroll-mt-28 space-y-6 px-4 py-8 sm:px-6 sm:py-10"
      >
        <header>
          <p className="text-sm font-bold text-brand-600">Quản trị</p>
          <h1 className="mt-2 text-3xl font-bold text-text">
            Danh mục dịch vụ
          </h1>
          <p className="mt-2 text-sm text-muted">
            Tạo, chỉnh sửa và quản lý trạng thái danh mục công khai.
          </p>
          {error && (
            <p
              role="alert"
              className="mt-5 rounded-md bg-danger-bg p-4 text-sm text-danger"
            >
              {error}
            </p>
          )}
        </header>

        <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,2fr)_minmax(20rem,1fr)]">
          <section
            className="rounded-lg border border-border bg-surface p-4 sm:p-6"
            aria-labelledby="category-form-title"
          >
            <h2
              id="category-form-title"
              className="text-xl font-bold text-text"
            >
              {editingId ? `Chỉnh sửa danh mục ${editingId}` : "Tạo danh mục"}
            </h2>
            <form
              className="mt-5 grid gap-4 sm:grid-cols-2"
              onSubmit={(event) => void submit(event)}
              noValidate
            >
              <FormField
                label="Mã danh mục"
                htmlFor="category-id"
                error={fieldErrors.id}
              >
                <input
                  id="category-id"
                  className={inputClass}
                  value={form.id}
                  disabled={editingId !== null}
                  maxLength={40}
                  pattern="[a-z0-9-]+"
                  onChange={(event) => updateForm("id", event.target.value)}
                  aria-invalid={!!fieldErrors.id}
                  aria-describedby="category-id-help"
                />
                <span id="category-id-help" className="text-xs text-muted">
                  Dùng chữ thường a-z, số 0-9 và dấu gạch ngang.
                </span>
              </FormField>
              <FormField
                label="Tên danh mục"
                htmlFor="category-name"
                error={fieldErrors.name}
              >
                <input
                  id="category-name"
                  className={inputClass}
                  value={form.name}
                  maxLength={80}
                  onChange={(event) => updateForm("name", event.target.value)}
                  aria-invalid={!!fieldErrors.name}
                />
              </FormField>
              <FormField
                label="Icon"
                htmlFor="category-icon"
                error={fieldErrors.icon}
              >
                <div className="relative">
                  <CategoryIcon
                    icon={form.icon}
                    className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-brand-600"
                    aria-hidden="true"
                  />
                  <Select
                    id="category-icon"
                    className={`${inputClass} pl-10`}
                    value={form.icon}
                    onChange={(event) => updateForm("icon", event.target.value)}
                    aria-invalid={!!fieldErrors.icon}
                    aria-describedby={
                      fieldErrors.icon ? "category-icon-error" : undefined
                    }
                  >
                    <option value="" disabled>
                      Chọn icon
                    </option>
                    {form.icon &&
                      !categoryIconOptions.some(
                        (option) => option.value === form.icon,
                      ) && (
                        <option value={form.icon}>
                          Icon hiện tại ({form.icon})
                        </option>
                      )}
                    {categoryIconOptions.map(({ value, label }) => (
                      <option key={value} value={value}>
                        {label}
                      </option>
                    ))}
                  </Select>
                </div>
              </FormField>
              <FormField
                label="Thứ tự hiển thị"
                htmlFor="category-order"
                error={fieldErrors.displayOrder}
              >
                <input
                  id="category-order"
                  type="number"
                  min={0}
                  step={1}
                  className={inputClass}
                  value={form.displayOrder}
                  onChange={(event) =>
                    updateForm("displayOrder", event.target.value)
                  }
                  aria-invalid={!!fieldErrors.displayOrder}
                />
              </FormField>
              <div className="sm:col-span-2">
                <FormField
                  label="Mô tả"
                  htmlFor="category-description"
                  error={fieldErrors.description}
                >
                  <Textarea
                    id="category-description"
                    className={`${inputClass} min-h-24 py-2`}
                    value={form.description}
                    maxLength={1000}
                    onChange={(event) =>
                      updateForm("description", event.target.value)
                    }
                    aria-invalid={!!fieldErrors.description}
                  />
                </FormField>
              </div>
              <div className="flex flex-wrap gap-3 sm:col-span-2 sm:justify-end">
                {editingId && (
                  <Button type="button" variant="cancel" onClick={resetForm}>
                    Hủy sửa
                  </Button>
                )}
                <Button type="submit" loading={saving}>
                  {editingId ? "Lưu thay đổi" : "Tạo danh mục"}
                </Button>
              </div>
            </form>
          </section>

          <section
            aria-labelledby="category-list-title"
            className="min-w-0 lg:sticky lg:top-24 lg:max-h-[calc(100vh-8rem)] lg:overflow-y-auto"
          >
            <h2
              id="category-list-title"
              className="mb-4 text-xl font-bold text-text"
            >
              Tất cả danh mục
            </h2>
            <div className="mb-4">
              <AdminSearch
                id="admin-category-search"
                label="Tìm danh mục"
                value={search}
                onChange={setSearch}
              />
            </div>
            {loading ? (
              <div
                className="space-y-3"
                role="status"
                aria-label="Đang tải danh mục"
              >
                <Skeleton className="h-24" />
                <Skeleton className="h-24" />
              </div>
            ) : filteredCategories.length ? (
              <div className="space-y-3">
                {filteredCategories.map((category) => (
                  <article
                    key={category.id}
                    className="flex flex-col gap-3 rounded-lg border border-border bg-surface p-3 sm:flex-row sm:items-center sm:justify-between"
                  >
                    <div className="min-w-0">
                      <div className="flex flex-wrap items-center gap-2">
                        <h3 className="font-bold text-text">{category.name}</h3>
                        <code className="rounded bg-bg px-2 py-1 text-xs text-muted">
                          {category.id}
                        </code>
                        <Badge tone={category.active ? "success" : "danger"}>
                          {" "}
                          {category.active ? "Đang bật" : "Đã tắt"}
                        </Badge>
                      </div>
                      <p className="mt-1 text-sm text-muted">
                        {category.description}
                      </p>
                      <p className="mt-1 text-xs text-muted">
                        Icon: {category.icon} · Thứ tự: {category.displayOrder}
                      </p>
                    </div>
                    <div className="flex shrink-0 gap-2">
                      <Button
                        type="button"
                        variant="secondary"
                        onClick={() => startEditing(category)}
                      >
                        Sửa
                      </Button>
                      <Button
                        type="button"
                        variant={category.active ? "destructive" : "secondary"}
                        onClick={() => setToggleTarget(category)}
                      >
                        {category.active ? "Tắt" : "Bật"}
                      </Button>
                    </div>
                  </article>
                ))}
              </div>
            ) : categories.length ? (
              <EmptyState
                title="Không tìm thấy danh mục phù hợp"
                description="Thử từ khóa khác để tìm trong danh sách."
              />
            ) : (
              <EmptyState
                title="Chưa có danh mục"
                description="Tạo danh mục đầu tiên bằng biểu mẫu phía trên."
              />
            )}
          </section>
        </div>
      </section>
      <ConfirmDialog
        open={toggleTarget !== null}
        title={
          toggleTarget?.active
            ? `Tắt danh mục “${toggleTarget.name}”?`
            : `Bật danh mục “${toggleTarget?.name}”?`
        }
        description={
          toggleTarget?.active
            ? "Danh mục sẽ bị ẩn khỏi trang công khai và không thể dùng để tạo gói hoặc đặt lịch mới."
            : "Danh mục sẽ hiển thị trở lại trên trang công khai."
        }
        confirmLabel={toggleTarget?.active ? "Tắt danh mục" : "Bật danh mục"}
        requireReason={toggleTarget?.active}
        minReasonLength={1}
        loading={toggleBusy}
        onCancel={() => setToggleTarget(null)}
        onConfirm={(reason) => void setCategoryActive(reason)}
      />
    </main>
  );
}
