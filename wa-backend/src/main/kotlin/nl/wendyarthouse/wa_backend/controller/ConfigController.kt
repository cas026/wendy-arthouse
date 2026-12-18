package nl.wendyarthouse.wa_backend.controller

import nl.wendyarthouse.wa_backend.dto.PublicConfigResponse
import org.springframework.beans.factory.annotation.Value
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/config")
class ConfigController(@Value("\${demo.mode:false}") private val demoMode: Boolean) {

    @GetMapping
    fun config() = PublicConfigResponse(demoMode = demoMode)
}
