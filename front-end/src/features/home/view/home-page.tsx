"use client";

import Image from "next/image";
import Link from "next/link";
import {
  ArrowRight,
  CalendarCheck,
  Search,
  ClipboardCheck,
} from "lucide-react";
import { SiteHeader } from "@/shared/layout/site-header";
import { ServiceArt } from "@/shared/components/service-art";
import { Footer } from "@/shared/layout/footer";
import { useCategories } from "@/shared/view-model/use-categories";
import { EmptyState, Skeleton } from "@/shared/ui/skeleton";
import styles from "./home-page.module.css";

const steps = [
  {
    icon: Search,
    title: "Chọn dịch vụ",
    text: "Xem hồ sơ đã duyệt và đánh giá của từng nhà cung cấp.",
  },
  {
    icon: CalendarCheck,
    title: "Đặt lịch",
    text: "Chọn gói, thời gian và địa chỉ thực hiện.",
  },
  {
    icon: ClipboardCheck,
    title: "Nhận xác nhận",
    text: "Theo dõi lịch hẹn và đánh giá sau khi hoàn thành.",
  },
];

export function HomePage() {
  const catalog = useCategories();
  const { categories, loading, error } = catalog;
  return (
    <main id="main-content" className={styles.home}>
      <SiteHeader catalog={catalog} />
      <section id="content-start" tabIndex={-1} className={styles.hero}>
        <Image
          src="/art/hero.webp"
          fill
          sizes="100vw"
          preload
          alt=""
          className="object-cover"
        />
        <div className={styles.wrap}>
          <h1>
            Tìm dịch vụ tốt cho
            <br /> ngôi nhà của bạn
          </h1>
          <p>
            Từ dọn dẹp đến sửa chữa, chọn người phù hợp và đặt lịch theo thời
            gian của bạn.
          </p>
          <Link href="#services" className="action primary large">
            Khám phá dịch vụ <ArrowRight size={19} aria-hidden="true" />
          </Link>
        </div>
      </section>
      <section
        id="services"
        aria-labelledby="services-title"
        className={styles.wrap}
      >
        <h2 id="services-title">Danh mục dịch vụ</h2>
        {loading ? (
          <div
            className={styles.grid}
            role="status"
            aria-label="Đang tải danh mục"
          >
            {[0, 1, 2, 3].map((item) => (
              <Skeleton key={item} className="aspect-square" />
            ))}
          </div>
        ) : error ? (
          <p role="alert" className="rounded-md bg-danger-bg p-4 text-danger">
            {error}
          </p>
        ) : categories.length ? (
          <div className={styles.grid}>
            {categories.map((category) => (
              <Link
                key={category.id}
                href={`/services/${encodeURIComponent(category.id)}`}
                aria-label={`${category.name}: ${category.description}`}
                className={styles.card}
              >
                <div className={styles.picture}>
                  <ServiceArt
                    id={category.id}
                    sizes="(max-width: 640px) 50vw, (max-width: 1023px) 33vw, 320px"
                  />
                </div>
                <h3>{category.name}</h3>
                <p>{category.description}</p>
              </Link>
            ))}
          </div>
        ) : (
          <EmptyState
            title="Chưa có danh mục dịch vụ"
            description="Các dịch vụ mới sẽ xuất hiện tại đây."
          />
        )}
      </section>
      <section aria-labelledby="booking-steps-title" className={styles.wrap}>
        <h2 id="booking-steps-title">Đặt lịch với Nhà Tốt trong 3 bước</h2>
        <ol className={styles.steps}>
          {steps.map(({ icon: Icon, title, text }, i) => (
            <li key={title}>
              <Icon aria-hidden="true" size={28} />
              <div>
                <h3>
                  {i + 1}. {title}
                </h3>
                <p>{text}</p>
              </div>
            </li>
          ))}
        </ol>
      </section>
      <Footer catalog={catalog} />
    </main>
  );
}
