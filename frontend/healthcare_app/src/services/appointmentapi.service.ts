import { HttpClient, HttpHeaders } from "@angular/common/http";
import { inject, Injectable } from "@angular/core";
import { AuthApiService } from "./authapi.service";
import { AppointmentData } from "../app/models/AppointmentData";
import { Appointment } from "../app/models/Appointment";
import { PageResponse } from "../app/models/PageResponse";
import { BASE_URLS } from "../environment/environment";

@Injectable({providedIn: 'root'})
export class AppointmentApiService{
    private BASE_URL = BASE_URLS.APPOINTMENT_BASE_URL;
    
    private httpClient = inject(HttpClient);
    private authService = inject(AuthApiService);

    // GET an appointment by id
    // GET http://localhost:9090/appointments/{id}
    getAppointmentById(id: string){
        const jwtToken = this.authService.getToken()
        const authHeader = new HttpHeaders({ 'Authorization': `Bearer ${jwtToken}` });

        return this.httpClient.get<Appointment>(
            `${this.BASE_URL}/${id}`,
            {
                headers: authHeader
            }
        )
    }

    // One page of appointments for a user, filtered and sorted in the database
    getAppointmentPage(query: {
        userId: string,
        role: string,
        status: string,
        patientName: string,
        doctorName: string,
        appointmentId: string,
        page: number,
        size: number
    }){
        const jwtToken = this.authService.getToken()
        const authHeader = new HttpHeaders({ 'Authorization': `Bearer ${jwtToken}` });

        let params: Record<string, string> = {
            page: String(query.page),
            size: String(query.size),
            sortBy: 'timeSlotStart',
            sortDir: 'desc'
        };
        if(query.role === 'PATIENT'){
            params = {...params, patientId: query.userId}
        }else{
            params = {...params, doctorId: query.userId}
        }
        if(query.status != ''){
            params = {...params, status: query.status}
        }
        if(query.patientName != ''){
            params = {...params, patientName: query.patientName}
        }
        if(query.doctorName != ''){
            params = {...params, doctorName: query.doctorName}
        }
        if(query.appointmentId != ''){
            params = {...params, appointmentId: query.appointmentId}
        }
        return this.httpClient.get<PageResponse<Appointment>>(
            `${this.BASE_URL}/page`,
            {
                params,
                headers: authHeader
            }
        )
    }

    // Book an appointment
    // POST http://localhost:9090/appointments
    bookAppointment(data: AppointmentData){
        const jwtToken = this.authService.getToken()
        const authHeader = new HttpHeaders({ 'Authorization': `Bearer ${jwtToken}` });

        return this.httpClient.post<Appointment>(
            `${this.BASE_URL}`,
            data,
            {
                headers: authHeader
            }
        )
    }

    // Cancel an appointment
    // PUT http://localhost:9090/appointments/cancel/{id}
    cancelAppointment(id: string){
        const jwtToken = this.authService.getToken()
        const authHeader = new HttpHeaders({ 'Authorization': `Bearer ${jwtToken}` });

        return this.httpClient.put<Appointment>(
            `${this.BASE_URL}/cancel/${id}`, {},
            {
                headers: authHeader
            }
        )
    }

    // Complete an appointment
    // PUT http://localhost:9090/appointments/complete/{id}
    completeAppointment(id: string){
        const jwtToken = this.authService.getToken()
        const authHeader = new HttpHeaders({ 'Authorization': `Bearer ${jwtToken}` });
        
        return this.httpClient.put<Appointment>(
            `${this.BASE_URL}/complete/${id}`, {},
            {
                headers: authHeader
            }
        )
    }
}