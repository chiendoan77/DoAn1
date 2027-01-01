"use client";

import { useEffect, useRef } from "react";
import type { ServiceCategory } from "@/shared/model/catalog-types";
import { SiteHeader } from "@/shared/layout/site-header";
import { Footer } from "@/shared/layout/footer";
import { ServiceBookingDialog } from "../booking/service-booking-dialog";
import { ServiceBookingAuthPrompt } from "../booking/service-booking-auth-prompt";
import { ServiceBookingConfirmation } from "../booking/service-booking-confirmation";
import { ServiceCatalogListing } from "./service-catalog-listing";
import { useServiceCatalog } from "@/features/catalog/view-model/use-service-catalog";

type Props = { category: ServiceCategory; categories: ServiceCategory[] };

export function ServiceCatalogPage({ category, categories }: Props) {
  const navigation = { categories, loading: false, error: "" };
  const catalog = useServiceCatalog(category);
  const { closeBooking, confirmOpen } = catalog;
  const bookingDialogRef = useRef<HTMLElement>(null);
  const closeButtonRef = useRef<HTMLButtonElement>(null);
  const bookingOpen = Boolean(catalog.selectedProvider);

  useEffect(() => {
    if (!bookingOpen) return;
    const previousOverflow = document.body.style.overflow;
    const previouslyFocused =
      document.activeElement instanceof HTMLElement
        ? document.activeElement
        : null;
    document.body.style.overflow = "hidden";
    closeButtonRef.current?.focus();
    return () => {
      document.body.style.overflow = previousOverflow;
      previouslyFocused?.focus();
    };
  }, [bookingOpen]);

  useEffect(() => {
    if (!bookingOpen || confirmOpen) return;

    function trapFocus(event: KeyboardEvent) {
      if (event.key === "Escape") {
        event.preventDefault();
        closeBooking();
        return;
      }
      if (event.key !== "Tab") return;

      const focusable = bookingDialogRef.current?.querySelectorAll<HTMLElement>(
        'a[href], button:not([disabled]), input:not([disabled]), textarea:not([disabled]), select:not([disabled]), [tabindex]:not([tabindex="-1"])',
      );
      if (!focusable?.length) {
        event.preventDefault();
        bookingDialogRef.current?.focus();
        return;
      }

      const first = focusable[0];
      const last = focusable[focusable.length - 1];
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
      }
    }

    window.addEventListener("keydown", trapFocus);
    return () => window.removeEventListener("keydown", trapFocus);
  }, [bookingOpen, closeBooking, confirmOpen]);

  return (
    <main id="main-content" className="min-h-screen bg-bg">
      <SiteHeader catalog={navigation} />
      <ServiceCatalogListing
        category={category}
        providers={catalog.providers}
        providerResult={catalog.providerResult}
        providerPage={catalog.providerPage}
        setProviderPage={catalog.setProviderPage}
        loading={catalog.loading}
        error={catalog.error}
        search={catalog.search}
        minimumRating={catalog.minimumRating}
        sort={catalog.sort}
        selectedProvider={catalog.selectedProvider}
        onSearchChange={catalog.setSearch}
        onMinimumRatingChange={catalog.setMinimumRating}
        onSortChange={catalog.setSort}
        onSearchSubmit={catalog.submitSearch}
        onReset={catalog.resetFilters}
        onChooseProvider={catalog.chooseProviderFromListing}
      />
      <ServiceBookingDialog
        provider={catalog.selectedProvider}
        selectedPackage={catalog.selectedPackage}
        visiblePackages={catalog.visiblePackages}
        packagesLoading={catalog.packagesLoading}
        packagesError={catalog.packagesError}
        scheduledAt={catalog.scheduledAt}
        minimumScheduledAt={catalog.minimumScheduledAt}
        bookingComplete={catalog.bookingComplete}
        address={catalog.address}
        description={catalog.description}
        bookingError={catalog.bookingError}
        bookingSubmitting={catalog.bookingSubmitting}
        bookingDialogRef={bookingDialogRef}
        closeButtonRef={closeButtonRef}
        onCloseBooking={catalog.closeBooking}
        onPrepareBooking={catalog.prepareBooking}
        onChoosePackage={catalog.choosePackage}
        onScheduledAtChange={catalog.setScheduledAt}
        onAddressChange={catalog.setAddress}
        onDescriptionChange={catalog.setDescription}
      />
      <ServiceBookingConfirmation
        provider={catalog.selectedProvider}
        selectedPackage={catalog.selectedPackage}
        scheduledAt={catalog.scheduledAt}
        address={catalog.address}
        open={catalog.confirmOpen}
        loading={catalog.bookingSubmitting}
        onCancel={() => catalog.setConfirmOpen(false)}
        onConfirm={() => void catalog.confirmBooking()}
      />
      <ServiceBookingAuthPrompt
        open={catalog.authPromptOpen}
        servicePath={catalog.servicePath}
        onClose={() => catalog.setAuthPromptOpen(false)}
      />
      <Footer catalog={navigation} />
    </main>
  );
}
