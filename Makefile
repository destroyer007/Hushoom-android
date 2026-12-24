.PHONY: update-ip show-ip set-auto

IP := $(shell ipconfig getifaddr en0 2>/dev/null || ipconfig getifaddr en1 2>/dev/null || echo "127.0.0.1")

show-ip: ## Display current detected Wi-Fi IP address and Base URL
	@echo "📡 Detected Wi-Fi IP: $(IP)"
	@echo "   App Base URL:      http://$(IP):8000"

set-auto: ## Set BASE_URL=AUTO in local.properties for zero-config dynamic IP auto-detection
	@if [ -f local.properties ]; then \
		if grep -q "^BASE_URL=" local.properties; then \
			sed -i '' 's/^BASE_URL=.*/BASE_URL=AUTO/' local.properties; \
		else \
			echo "BASE_URL=AUTO" >> local.properties; \
		fi; \
		echo "✓ Updated local.properties -> BASE_URL=AUTO (Dynamic IP Auto-Detection Enabled)"; \
	fi

update-ip: ## Update local.properties with current Mac Wi-Fi IP address
	@if [ -f local.properties ]; then \
		if grep -q "^BASE_URL=" local.properties; then \
			sed -i '' 's/^BASE_URL=.*/BASE_URL=http:\/\/$(IP):8000/' local.properties; \
		else \
			echo "BASE_URL=http://$(IP):8000" >> local.properties; \
		fi; \
		echo "✓ Updated local.properties -> BASE_URL=http://$(IP):8000"; \
	fi
