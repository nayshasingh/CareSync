import { HttpClient, HttpHeaders } from "@angular/common/http";
import { inject, Injectable } from "@angular/core";
import { AuthApiService } from "./authapi.service";
import { UserData } from "../app/models/UserData";
import { User } from "../app/models/User";
import { BASE_URLS } from "../environment/environment";
import { firstValueFrom } from "rxjs";

@Injectable({providedIn: 'root'})
export class UserApiService{
    private BASE_URL = BASE_URLS.USER_BASE_URL;
    private httpClient = inject(HttpClient);
    private authService = inject(AuthApiService);

    // Edit user profile
    // PUT http://localhost:9090/users
    editUserProfile(data: UserData){
        const jwtToken = this.authService.getToken()
        const authHeader = new HttpHeaders({ 'Authorization': `Bearer ${jwtToken}` });
        return this.httpClient.put<User>(
            `${this.BASE_URL}`,
            data,
            {
                headers: authHeader
            }
        )
    }

    // Delete user by id
    // DELETE http://localhost:9090/users/{id}
    deleteUserById(id: string){
        const jwtToken = this.authService.getToken()
        const authHeader = new HttpHeaders({ 'Authorization': `Bearer ${jwtToken}` });
        return this.httpClient.delete<User>(
            `${this.BASE_URL}/${id}`,
            {
                headers: authHeader
            }
        )
    }

    requestPasswordReset(email: string){
        return firstValueFrom(this.httpClient.post<{message: string}>(
            `${this.BASE_URL}/forgot-password`,
            { email }
        ));
    }

    resetPassword(token: string, newPassword: string){
        return firstValueFrom(this.httpClient.post<{message: string}>(
            `${this.BASE_URL}/reset-password`,
            { token, newPassword }
        ));
    }
}