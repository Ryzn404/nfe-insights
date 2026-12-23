import { onlineManager, useMutation, useQuery } from "@tanstack/react-query";
import { act, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";
import { Providers } from "./providers";

const load = vi.fn();
const send = vi.fn();

function Probe() {
  const query = useQuery({ queryKey: ["teste"], queryFn: load, retry: false });
  const mutation = useMutation({ mutationFn: send });
  return (
    <>
      <p>consulta: {query.status}</p>
      <button onClick={() => mutation.mutate()}>ação: {mutation.status}</button>
    </>
  );
}

afterEach(() => onlineManager.setOnline(true));

it("sem internet, mostra o erro em vez de esperar para sempre, e tenta de novo quando ela volta", async () => {
  onlineManager.setOnline(false);
  load.mockRejectedValueOnce(new Error("sem conexão")).mockResolvedValue("ok");
  send.mockRejectedValue(new Error("sem conexão"));
  render(<Providers><Probe /></Providers>);
  expect(await screen.findByText("consulta: error")).toBeInTheDocument();
  await userEvent.click(screen.getByRole("button"));
  expect(await screen.findByText("ação: error")).toBeInTheDocument();
  act(() => onlineManager.setOnline(true));
  expect(await screen.findByText("consulta: success")).toBeInTheDocument();
});
