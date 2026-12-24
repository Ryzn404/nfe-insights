"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useSearchParams } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { DropZone } from "@/components/import/DropZone";
import { ImportProgress } from "@/components/import/ImportProgress";
import { ImportReport } from "@/components/import/ImportReport";
import { Button } from "@/components/ui/Button";
import { Card } from "@/components/ui/Card";
import { ErrorAlert } from "@/components/ui/ErrorAlert";
import { ApiError, apiDelete, apiGet, apiPost, downloadFile } from "@/lib/api";
import type { ImportFileResult, ImportJob, InvoicePage } from "@/lib/types";
import { uploadFiles, validateSelection } from "@/lib/upload";
import { useYieldingRouter } from "@/lib/useYieldingRouter";

/** O identificador entra no caminho da API: com "../invoices", a tela consultaria outro endereço sem parar. */
const JOB_ID = /^[\w-]+$/;

const isDone = (job?: ImportJob) => job?.status === "COMPLETED" || job?.status === "FAILED";
const isMissing = (error: Error | null) => error instanceof ApiError && error.status === 404;

export function ImportScreen() {
  const router = useYieldingRouter();
  const queryClient = useQueryClient();
  const jobParam = useSearchParams().get("job");
  const jobId = jobParam && JOB_ID.test(jobParam) ? jobParam : null;

  const [uploadPercent, setUploadPercent] = useState<number | null>(null);
  const [selectionError, setSelectionError] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [confirmingDelete, setConfirmingDelete] = useState(false);
  const [deleted, setDeleted] = useState(false);
  const deleteTriggerRef = useRef<HTMLButtonElement>(null);
  const cancelRef = useRef<HTMLButtonElement>(null);
  const restoreFocus = useRef(false);
  /** Importação que a pessoa ainda não viu acabar: sem ?job= no endereço, a tela volta para ela. */
  const unseenJob = useRef<string | null>(null);

  const jobQuery = useQuery({
    queryKey: ["import-job", jobId],
    queryFn: () => apiGet<ImportJob>(`/api/imports/${jobId}`),
    enabled: !!jobId,
    retry: (count, error) => !isMissing(error) && count < 1,
    refetchInterval: (q) => (isDone(q.state.data) || isMissing(q.state.error) ? false : 500),
  });
  const missing = isMissing(jobQuery.error);
  // Apagada em outra aba, a importação deixa aqui a última resposta boa: a tela ficaria presa em "Processando".
  const job = missing ? undefined : jobQuery.data;

  const filesQuery = useQuery({
    queryKey: ["import-files", jobId],
    queryFn: () => apiGet<ImportFileResult[]>(`/api/imports/${jobId}/files`),
    enabled: !!jobId && isDone(job),
    staleTime: Infinity,
  });

  function openJob(id: string) {
    router.push(`/importar?job=${encodeURIComponent(id)}`);
  }

  // O que navega ou avisa na tela fica no mutate(): ele não chama de volta se a pessoa já saiu daqui.
  const upload = useMutation({
    // O navegador só informa o progresso depois de conectar, e um servidor parado pode demorar a acordar.
    onMutate: () => setUploadPercent(0),
    mutationFn: (files: File[]) => uploadFiles(files, setUploadPercent),
    onSuccess: (created) => {
      unseenJob.current = created.id;
    },
    onError: (e: Error) => setActionError(e.message),
    onSettled: () => setUploadPercent(null),
  });

  const sample = useMutation({
    mutationFn: () => apiPost<ImportJob>("/api/imports/sample"),
    onSuccess: (created) => {
      unseenJob.current = created.id;
    },
    onError: (e: Error) => setActionError(e.message),
  });

  const demo = useMutation({
    mutationFn: () => downloadFile("/api/samples/demo.zip"),
    onError: (e: Error) => setActionError(e.message),
  });

  const wipe = useMutation({
    mutationFn: () => apiDelete("/api/invoices"),
    onSuccess: () => {
      queryClient.removeQueries({ queryKey: ["import-job"] });
      queryClient.removeQueries({ queryKey: ["import-files"] });
      unseenJob.current = null;
      return queryClient.resetQueries();
    },
    onError: (e: Error) => {
      setConfirmingDelete(false);
      setActionError(e.message);
    },
  });

  function wipeAll() {
    wipe.mutate(undefined, {
      onSuccess: () => {
        setConfirmingDelete(false);
        setDeleted(true);
        router.replace("/importar");
      },
    });
  }

  // Ao abrir a confirmação, o foco vai para o botão seguro; ao fechar, volta ao gatilho
  // (assim que ele deixar de estar desabilitado, p. ex. depois de apagar).
  const wiping = wipe.isPending;
  useEffect(() => {
    if (confirmingDelete) {
      restoreFocus.current = true;
      cancelRef.current?.focus();
    } else if (restoreFocus.current && !wiping && deleteTriggerRef.current && !deleteTriggerRef.current.disabled) {
      restoreFocus.current = false;
      deleteTriggerRef.current.focus();
    }
  }, [confirmingDelete, wiping]);

  // Ao navegar, o Next esconde esta tela e guarda o estado: na volta, os avisos já não valeriam.
  useEffect(
    () => () => {
      setDeleted(false);
      setConfirmingDelete(false);
      setActionError(null);
      setSelectionError(null);
      restoreFocus.current = false;
    },
    [],
  );

  useEffect(() => {
    if (job && !isDone(job)) unseenJob.current = job.id;
    else if ((job || missing) && unseenJob.current === jobId) unseenJob.current = null;
  }, [job, jobId, missing]);

  // O menu e uma aba nova abrem /importar sem ?job=. A lista de notas já informa a importação que estiver rodando.
  useEffect(() => {
    if (jobParam) return;
    let left = false;
    async function resume() {
      const id = unseenJob.current ?? (await apiGet<InvoicePage>("/api/invoices", { size: 1 })).runningImportId;
      if (id && !left) router.replace(`/importar?job=${encodeURIComponent(id)}`);
    }
    resume().catch(() => {}); // sem resposta, a tela continua servindo para importar
    return () => {
      left = true;
    };
  }, [jobParam, router]);

  /** Cada ação começa sem os avisos da anterior. */
  function clearNotices() {
    setActionError(null);
    setSelectionError(null);
    setDeleted(false);
  }

  function handleFiles(files: File[]) {
    clearNotices();
    const result = validateSelection(files);
    if (!result.ok) {
      setSelectionError(result.message);
      return;
    }
    upload.mutate(files, { onSuccess: (created) => openJob(created.id) });
  }

  function loadSample() {
    clearNotices();
    sample.mutate(undefined, { onSuccess: (created) => openJob(created.id) });
  }

  function downloadDemo() {
    clearNotices();
    demo.mutate();
  }

  function askToDelete() {
    clearNotices();
    setConfirmingDelete(true);
  }

  const busy = upload.isPending || sample.isPending || (!!job && !isDone(job));
  const loadError = jobParam && !jobId ? "Importação não encontrada." : jobQuery.error?.message;
  const loadingReport = jobQuery.isLoading || (isDone(job) && filesQuery.isLoading);

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold">Importar notas</h1>
        <p className="mt-1 text-sm text-slate-600">Até 2.000 arquivos ou 50 MB por importação</p>
      </div>

      <Card className="space-y-4">
        <DropZone onFiles={handleFiles} disabled={busy} error={selectionError} />
        {uploadPercent !== null && <ImportProgress phase="uploading" uploadPercent={uploadPercent} />}
        <div className="flex flex-wrap items-center gap-3">
          <Button variant="secondary" onClick={loadSample} disabled={busy}>
            {sample.isPending ? "Carregando dados de exemplo…" : "Carregar dados de exemplo"}
          </Button>
          <Button variant="ghost" onClick={downloadDemo} disabled={demo.isPending}>
            {demo.isPending ? "Baixando ZIP de demonstração…" : "Baixar ZIP de demonstração"}
          </Button>
          <Button ref={deleteTriggerRef} variant="danger" className="sm:ml-auto" onClick={askToDelete} disabled={busy || wipe.isPending}>
            Apagar todos os dados
          </Button>
        </div>
        {confirmingDelete && (
          <div
            role="alertdialog"
            aria-labelledby="confirm-title"
            aria-describedby="confirm-desc"
            onKeyDown={(e) => {
              if (e.key === "Escape" && !wipe.isPending) setConfirmingDelete(false);
            }}
            className="rounded-md border border-red-200 bg-red-50 p-4"
          >
            <p id="confirm-title" className="font-medium text-red-900">Apagar todos os dados?</p>
            <p id="confirm-desc" className="mt-1 text-sm text-red-900">
              Todas as notas importadas serão removidas. Esta ação não pode ser desfeita.
            </p>
            <div className="mt-3 flex gap-2">
              <Button variant="danger" onClick={wipeAll} disabled={wipe.isPending}>
                {wipe.isPending ? "Apagando…" : "Sim, apagar tudo"}
              </Button>
              <Button ref={cancelRef} variant="secondary" onClick={() => setConfirmingDelete(false)} disabled={wipe.isPending}>
                Cancelar
              </Button>
            </div>
          </div>
        )}
      </Card>

      {actionError && (
        <p role="alert" className="rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-800">{actionError}</p>
      )}
      {deleted && !jobId && (
        <p role="status" className="rounded-md border border-teal-200 bg-teal-50 p-3 text-sm text-teal-900">
          Todos os dados foram apagados.
        </p>
      )}
      {loadError && (
        <p role="alert" className="rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-800">{loadError}</p>
      )}

      {loadingReport && <p role="status" className="text-sm text-slate-600">Carregando o relatório…</p>}
      {job && !isDone(job) && (
        <Card>
          <ImportProgress phase="processing" processed={job.processedFiles} total={job.totalFiles} />
        </Card>
      )}
      {job?.status === "FAILED" && (
        <p role="alert" className="rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-800">
          A importação falhou{job.failureMessage ? `: ${job.failureMessage}` : "."}
        </p>
      )}
      {job && isDone(job) && filesQuery.data && <ImportReport job={job} files={filesQuery.data} />}
      {job && isDone(job) && filesQuery.isError && (
        <ErrorAlert onRetry={() => filesQuery.refetch()} retrying={filesQuery.isFetching}>
          Não foi possível carregar o relatório de arquivos. {filesQuery.error.message}
        </ErrorAlert>
      )}
    </div>
  );
}
