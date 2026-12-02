package pe.edu.utp.microcreditos.service;

import pe.edu.utp.microcreditos.record.CuotaResponse;

import java.util.List;

public interface CuotaService {
    List<CuotaResponse> listarPorEstado(String estado);
}