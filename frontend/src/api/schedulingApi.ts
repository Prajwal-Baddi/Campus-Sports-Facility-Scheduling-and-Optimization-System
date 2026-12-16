import { post } from "./client";
import type { AlternativesResult, BookingInput } from "../types";
export const schedulingApi = {
  alternatives: (body: BookingInput) => {
    const { purpose: _purpose, ...request } = body;
    return post<AlternativesResult>("/scheduling/alternatives", request);
  },
};
