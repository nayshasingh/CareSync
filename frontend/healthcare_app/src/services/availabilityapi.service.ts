import { inject, Injectable } from "@angular/core";
import { AuthApiService } from "./authapi.service";
import { HttpClient, HttpHeaders } from "@angular/common/http";
import { AvailabilityData } from "../app/models/AvailabilityData";
import { Availability } from "../app/models/Availability";
import { PageResponse } from "../app/models/PageResponse";
import { BASE_URLS } from "../environment/environment";

@Injectable({providedIn: 'root'})
export class AvailabilityApiService{
    private BASE_URL = BASE_URLS.AVAILABILITY_BASE_URL;

    private httpClient = inject(HttpClient);
    private authService = inject(AuthApiService);

    getAvailabilityPage(query: {
        doctorId?: string,
        doctorName?: string | null,
        timeSlotStart?: string | null,
        timeSlotEnd?: string | null,
        availableOnly: boolean,
        page: number,
        size: number
    }){
        const jwtToken = this.authService.getToken()
        const authHeader = new HttpHeaders({ 'Authorization': `Bearer ${jwtToken}` });

        let params: Record<string, string> = {
            page: String(query.page),
            size: String(query.size),
            sortBy: 'timeSlotStart',
            sortDir: 'asc'
        };
        if(query.doctorId){
            params = {...params, doctorId: query.doctorId}
        }
        if(query.doctorName){
            params = {...params, namePrefix: query.doctorName}
        }
        if(query.timeSlotStart){
            params = {...params, timeSlotStart: query.timeSlotStart}
        }
        if(query.timeSlotEnd){
            params = {...params, timeSlotEnd: query.timeSlotEnd}
        }
        if(query.availableOnly){
            params = {...params, isAvailable: 'true'}
        }

        return this.httpClient.get<PageResponse<Availability>>(
            `${this.BASE_URL}/page`,
            {
                params,
                headers: authHeader
            }
        )
    }

    // Create an availability
    // POST http://localhost:9090/availabilities
    createAvailability(data: AvailabilityData){
        const jwtToken = this.authService.getToken()
        const authHeader = new HttpHeaders({ 'Authorization': `Bearer ${jwtToken}` });
        return this.httpClient.post<Availability>(
            `${this.BASE_URL}`,
            data,
            {
                headers: authHeader
            }
        )
    }

    // Delete an availability
    // DELETE http://localhost:9090/availabilities/{id}
    deleteAvailabilityById(id: string){
        const jwtToken = this.authService.getToken()
        const authHeader = new HttpHeaders({ 'Authorization': `Bearer ${jwtToken}` });

        return this.httpClient.delete<Availability>(
            `${this.BASE_URL}/${id}`,
            {
                headers: authHeader
            }
        )
    }

    // Edit an availability
    // PUT http://localhost:9090/availabilities
    editAvailability(data: {
        doctorId: string,
        availabilityId: string,
        timeSlotStart: string,
        timeSlotEnd: string
    }){
        const jwtToken = this.authService.getToken()
        const authHeader = new HttpHeaders({ 'Authorization': `Bearer ${jwtToken}` });
        
        return this.httpClient.put<Availability>(
            `${this.BASE_URL}`,
            data,
            {
                headers: authHeader
            }
        )
    }
}