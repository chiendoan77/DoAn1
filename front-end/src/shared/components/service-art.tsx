import Image from "next/image";

const illustrations = new Map([
  ["cleaning", "cleaning"],
  ["repair", "repair"],
  ["dieu-hoa", "cooling"],
  ["plumbing", "plumbing"],
]);

export function ServiceArt({ id, sizes }: { id?: string; sizes: string }) {
  return (
    <Image
      alt=""
      loading={id ? "lazy" : "eager"}
      fill
      sizes={sizes}
      className="object-cover"
      src={`/art/${illustrations.get(id ?? "") ?? "house"}.webp`}
    />
  );
}
