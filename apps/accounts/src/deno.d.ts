/** Sepotong kecil Deno yang dipakai `index.ts`; sisanya API web biasa. */
declare const Deno: {
  readonly env: { get(name: string): string | undefined };
  serve(handler: (request: Request) => Response | Promise<Response>): unknown;
};

declare module 'postgres' {
  interface Sql {
    unsafe(text: string, params?: never[]): Promise<Iterable<unknown>>;
  }
  export default function postgres(url: string, options?: object): Sql;
}
